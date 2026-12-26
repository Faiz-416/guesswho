package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.example.model.CharacterCard
import com.example.model.Deck
import com.example.model.HairStyle
import com.example.ui.components.CharacterAvatar
import com.example.ui.components.parseHexColor
import com.example.ui.theme.WhoColors
import com.example.ui.theme.WhoTextTokens
import com.example.viewmodel.ImportedDeckDraft
import java.util.UUID
import kotlinx.coroutines.launch

private val SkinPalette = listOf("#F5D5BE", "#E8B89A", "#D4956A", "#B57B56", "#8D583B")
private val HairPalette = listOf("#1E2022", "#3B281E", "#C85A32", "#D9A74A", "#D8D4CC")
private val CardBgPalette = listOf("#FFEDE8", "#E4F3FF", "#ECEAE3", "#E6F2EC")
private val SuggestedNames = listOf(
    "Jude", "Ruby", "Noah", "Eva", "Finn", "Lily", "Hugo", "Aria",
    "Cole", "Sage", "Milo", "Cleo", "Leo", "Maya", "Omar", "Nora",
)

@Composable
fun DeckEditorScreen(
    existingDeck: Deck?,
    importedDraft: ImportedDeckDraft?,
    onConsumeImportedDraft: () -> Unit,
    onImportZip: suspend (Uri) -> ZipImportResult,
    onCompressPickedPhoto: suspend (Uri) -> String?,
    onSaveDeck: suspend (deckId: String?, name: String, characters: List<CharacterCard>, isPublic: Boolean) -> Result<String>,
    onDeleteDeck: suspend (deckId: String) -> Result<Unit>,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val scope = rememberCoroutineScope()
    var deckTitle by remember(existingDeck?.id) {
        mutableStateOf(
            existingDeck?.name
                ?: importedDraft?.suggestedName
                ?: "My Custom Deck"
        )
    }
    var isPublic by remember(existingDeck?.id) {
        mutableStateOf(existingDeck?.isPublic ?: false)
    }
    val characters = remember(existingDeck?.id) {
        mutableStateListOf<CharacterCard>().apply {
            when {
                existingDeck != null -> addAll(existingDeck.characters)
                importedDraft != null -> addAll(importedDraft.cards.take(24))
            }
        }
    }

    var noticeBanner by remember(existingDeck?.id) {
        mutableStateOf(if (existingDeck == null) importedDraft?.noticeMessage else null)
    }
    var isImportingZip by remember { mutableStateOf(false) }

    LaunchedEffect(existingDeck?.id, importedDraft) {
        if (existingDeck == null && importedDraft != null) {
            onConsumeImportedDraft()
        }
    }

    var editingCharacter by remember { mutableStateOf<CharacterCard?>(null) }
    var isCreatingNewChar by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val zipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isImportingZip = true
                when (val result = onImportZip(uri)) {
                    is ZipImportResult.Success -> {
                        val wasEmpty = characters.isEmpty()
                        val remainingSlots = (24 - characters.size).coerceAtLeast(0)
                        val added = result.cards.take(remainingSlots)
                        characters.addAll(added)
                        if (wasEmpty && (deckTitle == "My Custom Deck" || deckTitle.isBlank())) {
                            deckTitle = result.suggestedDeckName.take(24)
                        }
                        noticeBanner = when {
                            remainingSlots == 0 ->
                                "Deck already has 24 characters; remove some before importing."
                            result.totalImagesFound > remainingSlots ->
                                "Imported ${added.size} characters (24 max per deck)."
                            else ->
                                "Imported ${added.size} characters from ZIP."
                        }
                    }
                    is ZipImportResult.Error -> {
                        noticeBanner = result.message
                    }
                }
                isImportingZip = false
            }
        }
    }

    val meetsCountRule = if (isPublic) {
        characters.size in 12..24
    } else {
        characters.size in 1..24
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WhoColors.LightSurface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 20.dp),
    ) {
        // Top Bar: Back + Editable Deck Title + Optional Delete + Save
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onBack,
                shape = RoundedCornerShape(12.dp),
                color = WhoColors.LightSurfaceCard,
                border = BorderStroke(1.dp, WhoColors.LightOutline),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("editor_back_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to My Decks",
                        tint = WhoColors.LightOnSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            OutlinedTextField(
                value = deckTitle,
                onValueChange = { deckTitle = it.take(24) },
                singleLine = true,
                placeholder = { Text("Deck name", style = WhoTextTokens.BodyMd) },
                textStyle = WhoTextTokens.TitleMd.copy(color = WhoColors.LightOnSurface),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = WhoColors.LightSurfaceCard,
                    unfocusedContainerColor = WhoColors.LightSurfaceCard,
                    focusedBorderColor = WhoColors.LightPrimary,
                    unfocusedBorderColor = WhoColors.LightOutline,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("deck_title_input"),
            )

            if (existingDeck != null && !existingDeck.builtIn) {
                Surface(
                    onClick = { showDeleteConfirm = true },
                    shape = RoundedCornerShape(12.dp),
                    color = WhoColors.LightSurfaceCard,
                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_deck_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete deck",
                            tint = WhoColors.Destructive,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Button(
                onClick = {
                    scope.launch {
                        isSaving = true
                        val result = onSaveDeck(existingDeck?.id, deckTitle, characters.toList(), isPublic)
                        isSaving = false
                        if (result.isSuccess) {
                            onBack()
                        }
                    }
                },
                enabled = deckTitle.trim().isNotEmpty() && meetsCountRule && !isSaving,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WhoColors.LightPrimary,
                    contentColor = WhoColors.LightOnPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_deck_button"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = WhoColors.LightOnPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(text = "Save", style = WhoTextTokens.LabelSm)
                }
            }
        }

        // Visibility Toggle, Import ZIP, and Counter Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = { isPublic = !isPublic },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isPublic) WhoColors.PlayerTwoSurface else WhoColors.LightSurfaceCard,
                    border = BorderStroke(
                        1.dp,
                        if (isPublic) WhoColors.PlayerTwo else WhoColors.LightOutline,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("deck_visibility_toggle"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (isPublic) Icons.Filled.Public else Icons.Filled.Lock,
                            contentDescription = if (isPublic) "Public deck" else "Private deck",
                            tint = if (isPublic) WhoColors.OnPlayerTwoSurface else WhoColors.LightOnSurface,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (isPublic) "Public" else "Private",
                            style = WhoTextTokens.LabelSm,
                            color = if (isPublic) WhoColors.OnPlayerTwoSurface else WhoColors.LightOnSurface,
                        )
                    }
                }

                if (characters.size < 24) {
                    Surface(
                        onClick = {
                            if (!isImportingZip) {
                                zipLauncher.launch(
                                    arrayOf(
                                        "application/zip",
                                        "application/x-zip-compressed",
                                        "application/octet-stream",
                                    )
                                )
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = WhoColors.LightSurfaceCard,
                        border = BorderStroke(1.dp, WhoColors.LightOutline),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("editor_import_zip_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isImportingZip) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    color = WhoColors.LightOnSurface,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.FolderZip,
                                    contentDescription = "Import ZIP",
                                    tint = WhoColors.LightOnSurface,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = if (isImportingZip) "Reading..." else "Import ZIP",
                                style = WhoTextTokens.LabelSm,
                                color = WhoColors.LightOnSurface,
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = WhoColors.LightSurfaceCard,
                border = BorderStroke(1.dp, WhoColors.LightOutline),
            ) {
                Text(
                    text = "${characters.size} / 24 max",
                    style = WhoTextTokens.MonoSm,
                    color = WhoColors.LightOnSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        val currentNotice = noticeBanner
        if (!currentNotice.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = WhoColors.LightSurfaceCard,
                border = BorderStroke(1.dp, WhoColors.LightOutline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .testTag("editor_zip_notice"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = currentNotice,
                        style = WhoTextTokens.BodyMd,
                        color = WhoColors.LightOnSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clickable { noticeBanner = null },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss notice",
                            tint = WhoColors.LightMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        // 3-Column Character Slot Grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(characters, key = { it.id }) { character ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(WhoColors.LightSurfaceCard)
                            .border(1.dp, WhoColors.LightOutline, RoundedCornerShape(12.dp))
                            .clickable {
                                isCreatingNewChar = false
                                editingCharacter = character
                            }
                            .padding(8.dp)
                            .testTag("editor_slot_${character.id}"),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            CharacterAvatar(
                                character = character,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f),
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

                    // Remove badge with 48dp accessible touch target
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 8.dp, y = (-8).dp)
                            .minimumInteractiveComponentSize()
                            .clickable { characters.removeAll { it.id == character.id } }
                            .testTag("remove_character_${character.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(WhoColors.LightSurfaceCard)
                                .border(1.dp, WhoColors.LightOutline, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Remove ${character.name}",
                                tint = WhoColors.LightOnSurface,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            if (characters.size < 24) {
                item(key = "add_slot") {
                    val outlineColor = WhoColors.LightOutline
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 116.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(WhoColors.LightSurface)
                            .drawBehind {
                                drawRoundRect(
                                    color = outlineColor,
                                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                                    style = Stroke(
                                        width = 2.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                                    ),
                                )
                            }
                            .clickable {
                                val nextIndex = characters.size
                                val suggestedName = SuggestedNames[nextIndex % SuggestedNames.size]
                                isCreatingNewChar = true
                                editingCharacter = CharacterCard(
                                    id = "char_${UUID.randomUUID().toString().take(8)}",
                                    name = suggestedName,
                                    skinHex = SkinPalette[nextIndex % SkinPalette.size],
                                    hairHex = HairPalette[nextIndex % HairPalette.size],
                                    hairStyle = HairStyle.entries[nextIndex % HairStyle.entries.size].key,
                                    glasses = nextIndex % 3 == 1,
                                    hat = nextIndex % 4 == 2,
                                    beard = nextIndex % 5 == 3,
                                    smile = true,
                                    earrings = nextIndex % 4 == 0,
                                    bgHex = CardBgPalette[nextIndex % CardBgPalette.size],
                                )
                            }
                            .padding(8.dp)
                            .testTag("add_character_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = null,
                                tint = WhoColors.LightMuted,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                text = "+ Add",
                                style = WhoTextTokens.LabelSm,
                                color = WhoColors.LightMuted,
                            )
                        }
                    }
                }
            }
        }

        // Bottom Minimum Requirement Note
        HorizontalDivider(color = WhoColors.LightOutline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isPublic) {
                    "Public decks require 12–24 characters"
                } else {
                    "Minimum 12 characters to play"
                },
                style = WhoTextTokens.LabelSm,
                color = WhoColors.LightMuted,
            )
            val isReady = characters.size >= 12
            Text(
                text = if (isReady) "Ready to play" else "Need ${12 - characters.size} more",
                style = WhoTextTokens.LabelSm,
                color = if (isReady) WhoColors.VoiceActive else WhoColors.PlayerOne,
            )
        }
    }

    val charToEdit = editingCharacter
    if (charToEdit != null) {
        CharacterEditorDialog(
            initial = charToEdit,
            isNew = isCreatingNewChar,
            onCompressPickedPhoto = onCompressPickedPhoto,
            onDismiss = { editingCharacter = null },
            onConfirm = { savedChar ->
                if (isCreatingNewChar) {
                    if (characters.size < 24) {
                        characters.add(savedChar)
                    }
                } else {
                    val idx = characters.indexOfFirst { it.id == savedChar.id }
                    if (idx >= 0) {
                        characters[idx] = savedChar
                    }
                }
                editingCharacter = null
            },
        )
    }

    if (showDeleteConfirm && existingDeck != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = WhoColors.LightSurfaceCard,
            title = { Text("Delete Deck?", style = WhoTextTokens.HeadlineMd) },
            text = {
                Text(
                    "Remove \"${existingDeck.name}\" permanently?",
                    style = WhoTextTokens.BodyMd,
                    color = WhoColors.LightMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            val res = onDeleteDeck(existingDeck.id)
                            if (res.isSuccess) {
                                onBack()
                            }
                        }
                    },
                ) {
                    Text("Delete", color = WhoColors.Destructive, style = WhoTextTokens.LabelLg)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = WhoColors.LightOnSurface, style = WhoTextTokens.LabelLg)
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CharacterEditorDialog(
    initial: CharacterCard,
    isNew: Boolean,
    onCompressPickedPhoto: suspend (Uri) -> String?,
    onDismiss: () -> Unit,
    onConfirm: (CharacterCard) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var card by remember(initial.id) { mutableStateOf(initial) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val localPath = onCompressPickedPhoto(uri)
                if (localPath != null) {
                    card = card.copy(photoPath = localPath)
                }
            }
        }
    }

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
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = if (isNew) "Add Character" else "Edit Character",
                    style = WhoTextTokens.HeadlineMd,
                    color = WhoColors.LightOnSurface,
                )

                // Avatar Preview + Photo Picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CharacterAvatar(
                        character = card,
                        modifier = Modifier
                            .size(84.dp)
                            .border(1.dp, WhoColors.LightOutline, RoundedCornerShape(12.dp)),
                        cornerRadiusDp = 12,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, WhoColors.LightOutline),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("choose_photo_button"),
                        ) {
                            Text("Choose Photo", style = WhoTextTokens.LabelSm)
                        }
                        if (card.photoPath.isNotBlank()) {
                            TextButton(
                                onClick = { card = card.copy(photoPath = "") },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Use Avatar", color = WhoColors.LightMuted, style = WhoTextTokens.LabelSm)
                            }
                        }
                    }
                }

                // Name Input
                OutlinedTextField(
                    value = card.name,
                    onValueChange = { card = card.copy(name = it.take(16)) },
                    label = { Text("Character Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("character_name_input"),
                )

                if (card.photoPath.isBlank()) {
                    Text("Hair Style", style = WhoTextTokens.LabelSm, color = WhoColors.LightMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HairStyle.entries.forEach { style ->
                            val selected = card.hairStyle == style.key
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable { card = card.copy(hairStyle = style.key) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) WhoColors.LightPrimary else WhoColors.LightSurface)
                                        .border(1.dp, WhoColors.LightOutline, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = style.label,
                                        style = WhoTextTokens.LabelSm,
                                        color = if (selected) WhoColors.LightOnPrimary else WhoColors.LightOnSurface,
                                    )
                                }
                            }
                        }
                    }

                    Text("Traits", style = WhoTextTokens.LabelSm, color = WhoColors.LightMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TraitToggleChip("Glasses", card.glasses) { card = card.copy(glasses = it) }
                        TraitToggleChip("Hat", card.hat) { card = card.copy(hat = it) }
                        TraitToggleChip("Beard", card.beard) { card = card.copy(beard = it) }
                        TraitToggleChip("Smile", card.smile) { card = card.copy(smile = it) }
                        TraitToggleChip("Earrings", card.earrings) { card = card.copy(earrings = it) }
                    }

                    ColorSwatchRow(
                        label = "Skin",
                        hexes = SkinPalette,
                        selectedHex = card.skinHex,
                        onSelect = { card = card.copy(skinHex = it) },
                    )
                    ColorSwatchRow(
                        label = "Hair",
                        hexes = HairPalette,
                        selectedHex = card.hairHex,
                        onSelect = { card = card.copy(hairHex = it) },
                    )
                    ColorSwatchRow(
                        label = "Card",
                        hexes = CardBgPalette,
                        selectedHex = card.bgHex,
                        onSelect = { card = card.copy(bgHex = it) },
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, WhoColors.LightOutline),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                    ) {
                        Text("Cancel", style = WhoTextTokens.LabelLg, color = WhoColors.LightOnSurface)
                    }
                    Button(
                        onClick = {
                            val cleanName = card.name.trim().ifEmpty { "Player" }
                            onConfirm(card.copy(name = cleanName))
                        },
                        enabled = card.name.trim().isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WhoColors.LightPrimary,
                            contentColor = WhoColors.LightOnPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("confirm_character_button"),
                    ) {
                        Text(if (isNew) "Add" else "Done", style = WhoTextTokens.LabelLg)
                    }
                }
            }
        }
    }
}

@Composable
private fun TraitToggleChip(
    label: String,
    active: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable { onToggle(!active) },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(9999.dp))
                .background(if (active) WhoColors.PlayerTwoSurface else WhoColors.LightSurface)
                .border(
                    width = 1.dp,
                    color = if (active) WhoColors.PlayerTwo else WhoColors.LightOutline,
                    shape = RoundedCornerShape(9999.dp),
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                text = label,
                style = WhoTextTokens.LabelSm,
                color = if (active) WhoColors.OnPlayerTwoSurface else WhoColors.LightOnSurface,
            )
        }
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    hexes: List<String>,
    selectedHex: String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = WhoTextTokens.LabelSm, color = WhoColors.LightMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            hexes.forEach { hex ->
                val isSelected = selectedHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clickable { onSelect(hex) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(parseHexColor(hex, WhoColors.LightSurfaceContainer))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) WhoColors.LightPrimary else WhoColors.LightOutline,
                                shape = CircleShape,
                            ),
                    )
                }
            }
        }
    }
}
