package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.CharacterCard
import com.example.model.WinReason
import com.example.ui.components.CharacterAvatar
import com.example.ui.theme.WhoColors
import com.example.ui.theme.WhoTextTokens

@Composable
fun ResultScreen(
    turnsPlayed: Int,
    winnerPlayer: Int,
    headline: String,
    winReason: WinReason?,
    p1Secret: CharacterCard?,
    p2Secret: CharacterCard?,
    onRematch: () -> Unit,
    onHome: () -> Unit,
) {
    BackHandler(onBack = onHome)

    val winnerColor = if (winnerPlayer == 1) WhoColors.PlayerOne else WhoColors.PlayerTwo
    val winnerSurface = if (winnerPlayer == 1) WhoColors.PlayerOneSurface else WhoColors.PlayerTwoSurface
    val onWinnerSurface = if (winnerPlayer == 1) WhoColors.OnPlayerOneSurface else WhoColors.OnPlayerTwoSurface

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WhoColors.LightSurface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top Turns Count
        Box(
            modifier = Modifier.padding(top = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(9999.dp),
                color = WhoColors.LightSurfaceContainer,
            ) {
                Text(
                    text = "$turnsPlayed TURNS PLAYED",
                    style = WhoTextTokens.MonoSm,
                    color = WhoColors.LightOnSurfaceContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        // Winner Headline + Side-by-Side Reveal
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(9999.dp),
                color = winnerSurface,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(winnerColor),
                    )
                    Text(
                        text = when (winReason) {
                            WinReason.CORRECT_GUESS -> "Correct Guess"
                            WinReason.WRONG_GUESS -> "Wrong Guess"
                            null -> "Match Over"
                        },
                        style = WhoTextTokens.LabelSm,
                        color = onWinnerSurface,
                    )
                }
            }

            Spacer(modifier = Modifier.size(8.dp))

            Text(
                text = headline,
                style = WhoTextTokens.DisplayLgMobile,
                color = WhoColors.LightOnSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.size(24.dp))

            // Side-by-Side Secret Reveal
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SecretRevealCard(
                    label = "Player 1",
                    character = p1Secret,
                    borderColor = WhoColors.PlayerOne,
                    pillBg = WhoColors.PlayerOneSurface,
                    pillText = WhoColors.OnPlayerOneSurface,
                    modifier = Modifier.weight(1f),
                )
                SecretRevealCard(
                    label = "Player 2",
                    character = p2Secret,
                    borderColor = WhoColors.PlayerTwo,
                    pillBg = WhoColors.PlayerTwoSurface,
                    pillText = WhoColors.OnPlayerTwoSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Bottom Thumb Zone: Rematch + Home
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = onRematch,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WhoColors.LightPrimary,
                    contentColor = WhoColors.LightOnPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("rematch_button"),
            ) {
                Text(text = "Rematch", style = WhoTextTokens.LabelLg)
            }

            OutlinedButton(
                onClick = onHome,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, WhoColors.LightOutline),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = WhoColors.LightSurfaceCard,
                    contentColor = WhoColors.LightOnSurfaceCard,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("result_home_button"),
            ) {
                Text(text = "Home", style = WhoTextTokens.LabelLg)
            }
        }
    }
}

@Composable
private fun SecretRevealCard(
    label: String,
    character: CharacterCard?,
    borderColor: androidx.compose.ui.graphics.Color,
    pillBg: androidx.compose.ui.graphics.Color,
    pillText: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = WhoColors.LightSurfaceCard,
        border = BorderStroke(2.dp, borderColor),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(9999.dp),
                color = pillBg,
            ) {
                Text(
                    text = label,
                    style = WhoTextTokens.LabelSm,
                    color = pillText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            if (character != null) {
                CharacterAvatar(
                    character = character,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    cornerRadiusDp = 12,
                )
                Text(
                    text = character.name,
                    style = WhoTextTokens.HeadlineMd,
                    color = WhoColors.LightOnSurface,
                )
            }
        }
    }
}
