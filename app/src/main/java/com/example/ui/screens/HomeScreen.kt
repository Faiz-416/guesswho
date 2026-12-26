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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Deck
import com.example.ui.theme.WhoColors
import com.example.ui.theme.WhoTextTokens

@Composable
fun HomeScreen(
    activeDeck: Deck,
    onOpenGuide: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartPassAndPlay: () -> Unit,
    onOpenOnlineSheet: () -> Unit,
    onOpenMyDecks: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WhoColors.LightSurface)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Safe Bar: Guide (?) and Settings (Gear) icon buttons only
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onOpenGuide,
                    shape = RoundedCornerShape(12.dp),
                    color = WhoColors.LightSurfaceCard,
                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("guide_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = stringResource(R.string.cd_how_to_play),
                            tint = WhoColors.LightOnSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.size(8.dp))
                Surface(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(12.dp),
                    color = WhoColors.LightSurfaceCard,
                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("settings_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.cd_settings),
                            tint = WhoColors.LightOnSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Upper-Center Typographic Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 80.dp)
                        .background(WhoColors.LightSurfaceCard, RoundedCornerShape(14.dp))
                        .border(1.dp, WhoColors.LightOutline, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "?",
                        style = WhoTextTokens.DisplayLgMobile,
                        color = WhoColors.PlayerOne,
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "WHO?",
                    style = WhoTextTokens.DisplayLgMobile,
                    color = WhoColors.LightOnSurface,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.subtitle_home),
                    style = WhoTextTokens.BodyMd,
                    color = WhoColors.LightMuted,
                    textAlign = TextAlign.Center,
                )
            }

            // Lower Thumb Zone
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onStartPassAndPlay,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WhoColors.LightPrimary,
                        contentColor = WhoColors.LightOnPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("pass_play_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Smartphone,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.action_pass_and_play),
                        style = WhoTextTokens.LabelLg,
                    )
                }

                OutlinedButton(
                    onClick = onOpenOnlineSheet,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = WhoColors.LightSurfaceCard,
                        contentColor = WhoColors.LightOnSurfaceCard,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("play_online_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Wifi,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.action_play_online),
                        style = WhoTextTokens.LabelLg,
                    )
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(9999.dp))
                        .background(WhoColors.LightSurface)
                        .border(1.dp, WhoColors.LightOutline, RoundedCornerShape(9999.dp))
                        .clickable(onClick = onOpenMyDecks)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("deck_chip_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Style,
                            contentDescription = null,
                            tint = WhoColors.LightMuted,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Deck: ${activeDeck.name} (${activeDeck.characters.size}) ▾",
                            style = WhoTextTokens.LabelSm,
                            color = WhoColors.LightOnSurface,
                        )
                    }
                }
            }
        }
    }
}
