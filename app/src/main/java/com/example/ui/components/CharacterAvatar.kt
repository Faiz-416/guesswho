package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.DeckImageStorage
import com.example.model.CharacterCard
import com.example.model.HairStyle
import com.example.ui.theme.WhoColors
import java.io.File

fun parseHexColor(hex: String, fallback: Color): Color {
    return try {
        val cleaned = hex.removePrefix("#")
        val value = cleaned.toLong(16)
        when (cleaned.length) {
            6 -> Color(0xFF000000L or value)
            8 -> Color(value)
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}

@Composable
fun CharacterAvatar(
    character: CharacterCard,
    eliminated: Boolean = false,
    modifier: Modifier = Modifier,
    cornerRadiusDp: Int = 8,
) {
    val bgColor = parseHexColor(character.bgHex, WhoColors.LightSurface)
    val skinColor = parseHexColor(character.skinHex, Color(0xFFE8B89A))
    val hairColor = parseHexColor(character.hairHex, Color(0xFF2C2826))
    val hairStyle = HairStyle.fromKey(character.hairStyle)

    val photoRef = character.photoPath.trim()
    val isRemotePhoto = DeckImageStorage.isRemotePhotoRef(photoRef)
    val isContentUri = photoRef.startsWith("content://", ignoreCase = true)
    val isLocalFile = photoRef.isNotBlank() && !isRemotePhoto && !isContentUri && File(photoRef).exists()
    val canAttemptPhoto = isRemotePhoto || isContentUri || isLocalFile

    var imageFailed by remember(photoRef) { mutableStateOf(false) }

    val imageModel: Any? = when {
        !canAttemptPhoto || imageFailed -> null
        isRemotePhoto || isContentUri -> Uri.parse(photoRef)
        else -> Uri.fromFile(File(photoRef))
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadiusDp.dp))
            .background(bgColor),
    ) {
        if (imageModel != null) {
            AsyncImage(
                model = imageModel,
                contentDescription = character.name,
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (eliminated) 0.45f else 1f),
            )
            if (eliminated) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawLine(
                        color = WhoColors.LightMuted,
                        start = Offset(size.width * 0.14f, size.height * 0.86f),
                        end = Offset(size.width * 0.86f, size.height * 0.14f),
                        strokeWidth = size.minDimension * 0.04f,
                        cap = StrokeCap.Round,
                    )
                }
            }
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (eliminated) 0.45f else 1f),
            ) {
                val s = size.minDimension / 80f
                val darkInk = WhoColors.LightPrimary

                // Hair back layer (long / bob)
                when (hairStyle) {
                    HairStyle.LONG -> {
                        drawRoundRect(
                            color = hairColor,
                            topLeft = Offset(18f * s, 28f * s),
                            size = Size(44f * s, 36f * s),
                            cornerRadius = CornerRadius(14f * s, 14f * s),
                        )
                    }
                    HairStyle.BOB -> {
                        drawRoundRect(
                            color = hairColor,
                            topLeft = Offset(19f * s, 26f * s),
                            size = Size(42f * s, 28f * s),
                            cornerRadius = CornerRadius(12f * s, 12f * s),
                        )
                    }
                    else -> Unit
                }

                // Shoulders
                val shoulderPath = Path().apply {
                    moveTo(24f * s, 74f * s)
                    cubicTo(24f * s, 62f * s, 56f * s, 62f * s, 56f * s, 74f * s)
                    close()
                }
                drawPath(shoulderPath, color = WhoColors.LightSurfaceContainer)

                // Face circle
                drawCircle(
                    color = skinColor,
                    radius = 19f * s,
                    center = Offset(40f * s, 42f * s),
                )

                // Beard
                if (character.beard) {
                    val beardColor = if (hairStyle == HairStyle.BALD) Color(0xFF2C2826) else hairColor
                    val beardPath = Path().apply {
                        moveTo(23f * s, 47f * s)
                        cubicTo(23f * s, 62f * s, 57f * s, 62f * s, 57f * s, 47f * s)
                        cubicTo(52f * s, 52f * s, 28f * s, 52f * s, 23f * s, 47f * s)
                        close()
                    }
                    drawPath(beardPath, color = beardColor)
                }

                // Hair top
                when (hairStyle) {
                    HairStyle.LONG -> {
                        val p = Path().apply {
                            moveTo(18f * s, 36f * s)
                            cubicTo(18f * s, 16f * s, 62f * s, 16f * s, 62f * s, 36f * s)
                            close()
                        }
                        drawPath(p, color = hairColor)
                    }
                    HairStyle.BOB -> {
                        val p = Path().apply {
                            moveTo(19f * s, 34f * s)
                            cubicTo(19f * s, 16f * s, 61f * s, 16f * s, 61f * s, 34f * s)
                            close()
                        }
                        drawPath(p, color = hairColor)
                    }
                    HairStyle.BUN -> {
                        drawCircle(color = hairColor, radius = 9f * s, center = Offset(40f * s, 14f * s))
                        val p = Path().apply {
                            moveTo(21f * s, 34f * s)
                            cubicTo(21f * s, 17f * s, 59f * s, 17f * s, 59f * s, 34f * s)
                            close()
                        }
                        drawPath(p, color = hairColor)
                    }
                    HairStyle.CURLY -> {
                        drawCircle(color = hairColor, radius = 8f * s, center = Offset(26f * s, 24f * s))
                        drawCircle(color = hairColor, radius = 9f * s, center = Offset(40f * s, 20f * s))
                        drawCircle(color = hairColor, radius = 8f * s, center = Offset(54f * s, 24f * s))
                    }
                    HairStyle.SHORT -> {
                        val p = Path().apply {
                            moveTo(21f * s, 34f * s)
                            cubicTo(21f * s, 18f * s, 59f * s, 18f * s, 59f * s, 34f * s)
                            cubicTo(52f * s, 28f * s, 28f * s, 28f * s, 21f * s, 34f * s)
                            close()
                        }
                        drawPath(p, color = hairColor)
                    }
                    HairStyle.BALD -> Unit
                }

                // Hat
                if (character.hat) {
                    val hatDome = Path().apply {
                        moveTo(20f * s, 28f * s)
                        cubicTo(20f * s, 14f * s, 60f * s, 14f * s, 60f * s, 28f * s)
                        close()
                    }
                    drawPath(hatDome, color = WhoColors.PlayerTwo)
                    drawRoundRect(
                        color = darkInk,
                        topLeft = Offset(14f * s, 26f * s),
                        size = Size(52f * s, 5f * s),
                        cornerRadius = CornerRadius(2.5f * s, 2.5f * s),
                    )
                }

                // Eyes
                drawCircle(color = darkInk, radius = 2.2f * s, center = Offset(31f * s, 40f * s))
                drawCircle(color = darkInk, radius = 2.2f * s, center = Offset(49f * s, 40f * s))

                // Glasses
                if (character.glasses) {
                    val stroke = Stroke(width = 2.2f * s)
                    drawRoundRect(
                        color = darkInk,
                        topLeft = Offset(25f * s, 36f * s),
                        size = Size(12f * s, 9f * s),
                        cornerRadius = CornerRadius(2.5f * s, 2.5f * s),
                        style = stroke,
                    )
                    drawRoundRect(
                        color = darkInk,
                        topLeft = Offset(43f * s, 36f * s),
                        size = Size(12f * s, 9f * s),
                        cornerRadius = CornerRadius(2.5f * s, 2.5f * s),
                        style = stroke,
                    )
                    drawLine(
                        color = darkInk,
                        start = Offset(37f * s, 40f * s),
                        end = Offset(43f * s, 40f * s),
                        strokeWidth = 2.2f * s,
                    )
                }

                // Mouth
                if (character.smile) {
                    val mouthPath = Path().apply {
                        moveTo(34f * s, 50f * s)
                        quadraticTo(40f * s, 55f * s, 46f * s, 50f * s)
                    }
                    drawPath(
                        path = mouthPath,
                        color = darkInk,
                        style = Stroke(width = 2.2f * s, cap = StrokeCap.Round),
                    )
                } else {
                    drawLine(
                        color = darkInk,
                        start = Offset(35f * s, 51f * s),
                        end = Offset(45f * s, 51f * s),
                        strokeWidth = 2.2f * s,
                        cap = StrokeCap.Round,
                    )
                }

                // Earrings
                if (character.earrings) {
                    drawCircle(color = WhoColors.PlayerOne, radius = 2.5f * s, center = Offset(19f * s, 44f * s))
                    drawCircle(color = WhoColors.PlayerOne, radius = 2.5f * s, center = Offset(61f * s, 44f * s))
                }
            }

            if (eliminated) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val s = size.minDimension / 80f
                    drawLine(
                        color = WhoColors.LightMuted,
                        start = Offset(10f * s, 70f * s),
                        end = Offset(70f * s, 10f * s),
                        strokeWidth = 2.5f * s,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}
