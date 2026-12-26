package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.WhoColors
import com.example.ui.theme.WhoTextTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideSheet(
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Question & Fair-Play Rules",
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
                        .testTag("guide_close_button"),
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Section 1: What You CAN Ask
                RulesSectionCard(
                    icon = Icons.Filled.CheckCircle,
                    accentColor = WhoColors.VoiceActive,
                    accentSurface = WhoColors.VoiceActiveSurface,
                    title = "What You CAN Ask",
                    bullets = listOf(
                        AnnotatedString("Visible traits: glasses, hats, hair color/style, facial hair, expressions, or accessories shown on the card."),
                        AnnotatedString("Broad split questions (e.g., \"Do they have facial hair?\" or \"Are they wearing glasses?\")."),
                        AnnotatedString("One clear yes-or-no question per turn."),
                    ),
                )

                // Section 2: What You CAN'T Ask
                RulesSectionCard(
                    icon = Icons.Filled.Cancel,
                    accentColor = WhoColors.PlayerOne,
                    accentSurface = WhoColors.PlayerOneSurface,
                    title = "What You CAN'T Ask",
                    bullets = listOf(
                        buildAnnotatedString {
                            append("\"Is it [Name]?\" as a normal question (that counts as your final ")
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = WhoColors.LightOnSurface)) {
                                append("Guess")
                            }
                            append(", and a wrong guess loses the round).")
                        },
                        AnnotatedString("Multi-part or trick questions (\"Are they tall, rich, or left-handed?\")."),
                        AnnotatedString("Off-card/unseen traits not shown on the deck portraits (e.g., age in numbers, job, backstory, real-world info)."),
                        AnnotatedString("Fishing for multiple clues at once (\"Tell me two things about them\")."),
                    ),
                )

                // Fair-Play Rule
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = WhoColors.PlayerTwoSurface,
                    border = BorderStroke(1.dp, WhoColors.PlayerTwo),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = WhoColors.PlayerTwo,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = WhoColors.OnPlayerTwoSurface)) {
                                    append("Fair-Play Rule: ")
                                }
                                append("Always answer honestly with YES or NO—no bluffing.")
                            },
                            style = WhoTextTokens.BodyMd,
                            color = WhoColors.OnPlayerTwoSurface,
                        )
                    }
                }
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WhoColors.LightPrimary,
                    contentColor = WhoColors.LightOnPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("guide_got_it_button"),
            ) {
                Text(
                    text = "Got it",
                    style = WhoTextTokens.LabelLg,
                )
            }
        }
    }
}

@Composable
private fun RulesSectionCard(
    icon: ImageVector,
    accentColor: Color,
    accentSurface: Color,
    title: String,
    bullets: List<AnnotatedString>,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = WhoColors.LightSurface,
        border = BorderStroke(1.dp, WhoColors.LightOutline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = title,
                    style = WhoTextTokens.TitleMd,
                    color = WhoColors.LightOnSurface,
                )
            }

            bullets.forEach { bullet ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = "•",
                        style = WhoTextTokens.BodyMd,
                        color = accentColor,
                    )
                    Text(
                        text = bullet,
                        style = WhoTextTokens.BodyMd,
                        color = WhoColors.LightMuted,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
