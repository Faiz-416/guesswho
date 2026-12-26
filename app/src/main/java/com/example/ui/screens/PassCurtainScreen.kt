package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.WhoColors
import com.example.ui.theme.WhoTextTokens

@Composable
fun PassCurtainScreen(
    targetPlayer: Int,
    badgeLabel: String,
    subtitle: String,
    onReady: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val accentColor = if (targetPlayer == 1) WhoColors.PlayerOne else WhoColors.PlayerTwo
    val accentSurface = if (targetPlayer == 1) WhoColors.PlayerOneSurface else WhoColors.PlayerTwoSurface
    val onAccentSurface = if (targetPlayer == 1) WhoColors.OnPlayerOneSurface else WhoColors.OnPlayerTwoSurface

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
        // Top Turn Pill
        Box(
            modifier = Modifier.heightIn(min = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(9999.dp),
                color = accentSurface,
                border = BorderStroke(1.dp, accentColor),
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
                            .background(accentColor),
                    )
                    Text(
                        text = badgeLabel,
                        style = WhoTextTokens.LabelSm,
                        color = onAccentSurface,
                    )
                }
            }
        }

        // Solid Matte Privacy Cover Message
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 80.dp, height = 96.dp)
                    .background(WhoColors.LightSurfaceCard, RoundedCornerShape(14.dp))
                    .border(1.dp, WhoColors.LightOutline, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.VisibilityOff,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Pass phone to Player $targetPlayer",
                style = WhoTextTokens.DisplayLgMobile,
                color = WhoColors.LightOnSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = subtitle,
                style = WhoTextTokens.BodyMd,
                color = WhoColors.LightMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 260.dp),
            )
        }

        // Thumb Zone Single Action
        Button(
            onClick = onReady,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = WhoColors.LightPrimary,
                contentColor = WhoColors.LightOnPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .heightIn(min = 56.dp)
                .testTag("pass_curtain_ready_button"),
        ) {
            Text(
                text = "Ready — Show Board",
                style = WhoTextTokens.LabelLg,
            )
        }
    }
}
