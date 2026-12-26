package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.RoomQuestion
import com.example.ui.theme.WhoColors
import com.example.ui.theme.WhoTextTokens

private val QuickTraits = listOf("Glasses", "Hat", "Hair", "Beard", "Smile")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuestionReplySheet(
    roomCode: String,
    playerNumber: Int,
    currentUserId: String,
    questions: List<RoomQuestion>,
    onSendQuestion: (String) -> Unit,
    onAnswerQuestion: (questionId: String, answer: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var questionInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val accentColor = if (playerNumber == 1) WhoColors.PlayerOne else WhoColors.PlayerTwo
    val pendingOpponentQuestion = questions.lastOrNull {
        it.answer.isBlank() && it.senderUid != currentUserId
    }

    LaunchedEffect(questions.size) {
        if (questions.isNotEmpty()) {
            listState.animateScrollToItem(questions.lastIndex)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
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
                        text = "Questions",
                        style = WhoTextTokens.HeadlineMd,
                        color = WhoColors.LightOnSurface,
                    )
                }
                Text(
                    text = "ROOM $roomCode",
                    style = WhoTextTokens.MonoSm,
                    color = WhoColors.LightMuted,
                )
            }

            // Simple Yes/No Chat Log
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = WhoColors.LightSurface,
                border = BorderStroke(1.dp, WhoColors.LightOutline),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp, max = 240.dp),
            ) {
                if (questions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = "No questions yet. Tap a trait below or type a yes/no question.",
                            style = WhoTextTokens.BodyMd,
                            color = WhoColors.LightMuted,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(questions, key = { _, item -> item.id }) { index, item ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = WhoColors.LightOutline,
                                    modifier = Modifier.padding(bottom = 10.dp),
                                )
                            }
                            val isMine = item.senderUid == currentUserId
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = when {
                                            isMine -> "You"
                                            item.answer.isBlank() -> "Opponent asks"
                                            else -> "Opponent"
                                        },
                                        style = WhoTextTokens.LabelSm,
                                        color = if (isMine) WhoColors.OnPlayerOneSurface else WhoColors.PlayerTwo,
                                    )
                                    Text(
                                        text = item.text,
                                        style = WhoTextTokens.BodyMd,
                                        color = WhoColors.LightOnSurface,
                                    )
                                }

                                val answer = item.answer.uppercase()
                                when (answer) {
                                    "YES" -> {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = WhoColors.PlayerTwoSurface,
                                            border = BorderStroke(1.dp, WhoColors.PlayerTwo),
                                        ) {
                                            Text(
                                                text = "YES",
                                                style = WhoTextTokens.MonoSm,
                                                color = WhoColors.OnPlayerTwoSurface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                    "NO" -> {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = WhoColors.LightSurfaceCard,
                                            border = BorderStroke(1.dp, WhoColors.LightOutline),
                                        ) {
                                            Text(
                                                text = "NO",
                                                style = WhoTextTokens.MonoSm,
                                                color = WhoColors.LightOnSurface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                    else -> {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = WhoColors.PlayerOneSurface,
                                        ) {
                                            Text(
                                                text = "...",
                                                style = WhoTextTokens.MonoSm,
                                                color = WhoColors.OnPlayerOneSurface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick-Tap Trait Chips
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                QuickTraits.forEach { trait ->
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(9999.dp))
                            .clickable {
                                questionInput = "Does your person have ${trait.lowercase()}?"
                            }
                            .testTag("trait_chip_${trait.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9999.dp))
                                .background(WhoColors.LightSurface)
                                .border(1.dp, WhoColors.LightOutline, RoundedCornerShape(9999.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = trait,
                                style = WhoTextTokens.LabelSm,
                                color = WhoColors.LightOnSurface,
                            )
                        }
                    }
                }
            }

            // Question Text Input + Send
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = questionInput,
                    onValueChange = { questionInput = it.take(160) },
                    placeholder = {
                        Text(
                            text = "Ask a yes/no question...",
                            style = WhoTextTokens.BodyMd,
                            color = WhoColors.LightMuted,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = WhoColors.LightSurface,
                        unfocusedContainerColor = WhoColors.LightSurface,
                        focusedBorderColor = WhoColors.LightPrimary,
                        unfocusedBorderColor = WhoColors.LightOutline,
                        focusedTextColor = WhoColors.LightOnSurface,
                        unfocusedTextColor = WhoColors.LightOnSurface,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("question_input"),
                )

                Surface(
                    onClick = {
                        val trimmed = questionInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onSendQuestion(trimmed)
                            questionInput = ""
                        }
                    },
                    enabled = questionInput.trim().isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    color = if (questionInput.trim().isNotEmpty()) {
                        WhoColors.LightPrimary
                    } else {
                        WhoColors.LightSurfaceContainer
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("send_question_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = "Send question",
                            tint = if (questionInput.trim().isNotEmpty()) {
                                WhoColors.LightOnPrimary
                            } else {
                                WhoColors.LightMuted
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Big YES / NO Response Buttons (Thumb Zone when answering opponent)
            if (pendingOpponentQuestion != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = { onAnswerQuestion(pendingOpponentQuestion.id, "YES") },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WhoColors.PlayerTwo,
                            contentColor = WhoColors.OnPlayerTwo,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .testTag("reply_yes_button"),
                    ) {
                        Text(text = "YES", style = WhoTextTokens.LabelLg)
                    }
                    OutlinedButton(
                        onClick = { onAnswerQuestion(pendingOpponentQuestion.id, "NO") },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, WhoColors.LightOutline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = WhoColors.LightSurfaceCard,
                            contentColor = WhoColors.LightOnSurface,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .testTag("reply_no_button"),
                    ) {
                        Text(text = "NO", style = WhoTextTokens.LabelLg)
                    }
                }
            }
        }
    }
}
