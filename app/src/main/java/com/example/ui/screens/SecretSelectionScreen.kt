package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CharacterCard
import com.example.ui.components.CharacterAvatar
import com.example.ui.theme.WhoColors
import com.example.ui.theme.WhoTextTokens

@Composable
fun SecretSelectionScreen(
    playerNumber: Int,
    characters: List<CharacterCard>,
    alreadyLockedCharacterId: String? = null,
    waitingForOpponent: Boolean = false,
    isBusy: Boolean = false,
    onLockSecret: (CharacterCard) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var selectedId by remember(characters, alreadyLockedCharacterId) {
        mutableStateOf(alreadyLockedCharacterId ?: characters.firstOrNull()?.id.orEmpty())
    }
    val selectedCharacter = characters.firstOrNull { it.id == selectedId } ?: characters.firstOrNull()

    val accentColor = if (playerNumber == 1) WhoColors.PlayerOne else WhoColors.PlayerTwo
    val accentSurface = if (playerNumber == 1) WhoColors.PlayerOneSurface else WhoColors.PlayerTwoSurface
    val onAccentSurface = if (playerNumber == 1) WhoColors.OnPlayerOneSurface else WhoColors.OnPlayerTwoSurface

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WhoColors.LightSurface)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top Slim Status Pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(WhoColors.LightSurface)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(9999.dp),
                color = accentSurface,
                border = BorderStroke(1.dp, accentColor),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                    )
                    Text(
                        text = if (waitingForOpponent) {
                            "Player $playerNumber: Secret locked!"
                        } else {
                            "Player $playerNumber: Pick your secret"
                        },
                        style = WhoTextTokens.LabelSm,
                        color = onAccentSurface,
                    )
                }
            }
        }
        HorizontalDivider(color = WhoColors.LightOutline)

        if (waitingForOpponent) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = WhoColors.LightSurfaceCard,
                    border = BorderStroke(2.dp, accentColor),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (selectedCharacter != null) {
                            CharacterAvatar(
                                character = selectedCharacter,
                                modifier = Modifier.size(96.dp),
                                cornerRadiusDp = 12,
                            )
                            Text(
                                text = selectedCharacter.name,
                                style = WhoTextTokens.HeadlineMd,
                                color = WhoColors.LightOnSurface,
                            )
                        }
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = accentColor,
                            strokeWidth = 2.5.dp,
                        )
                        Text(
                            text = "Waiting for opponent to pick their secret character...",
                            style = WhoTextTokens.BodyMd,
                            color = WhoColors.LightMuted,
                        )
                    }
                }
            }
        } else {
            // Spacious 3-Column Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(characters, key = { it.id }) { character ->
                    val isSelected = character.id == selectedId
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) accentSurface else WhoColors.LightSurfaceCard)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) accentColor else WhoColors.LightOutline,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable { selectedId = character.id }
                            .padding(8.dp)
                            .testTag("secret_card_${character.id}"),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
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
                }
            }

            // Bottom Sticky CTA (Thumb Zone)
            HorizontalDivider(color = WhoColors.LightOutline)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WhoColors.LightSurface)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Button(
                    onClick = {
                        selectedCharacter?.let(onLockSecret)
                    },
                    enabled = selectedCharacter != null && !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WhoColors.LightPrimary,
                        contentColor = WhoColors.LightOnPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("lock_secret_button"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = WhoColors.LightOnPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Lock In Secret: ${selectedCharacter?.name.orEmpty()}",
                            style = WhoTextTokens.LabelLg,
                        )
                    }
                }
            }
        }
    }
}
