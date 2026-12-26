package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val WhoLightColorScheme = lightColorScheme(
    primary = WhoColors.LightPrimary,
    onPrimary = WhoColors.LightOnPrimary,
    secondary = WhoColors.PlayerTwo,
    onSecondary = WhoColors.OnPlayerTwo,
    secondaryContainer = WhoColors.PlayerTwoSurface,
    onSecondaryContainer = WhoColors.OnPlayerTwoSurface,
    tertiary = WhoColors.PlayerOne,
    onTertiary = WhoColors.LightOnPrimary,
    tertiaryContainer = WhoColors.PlayerOneSurface,
    onTertiaryContainer = WhoColors.OnPlayerOneSurface,
    background = WhoColors.LightSurface,
    onBackground = WhoColors.LightOnSurface,
    surface = WhoColors.LightSurface,
    onSurface = WhoColors.LightOnSurface,
    surfaceVariant = WhoColors.LightSurfaceContainer,
    onSurfaceVariant = WhoColors.LightMuted,
    surfaceContainerLowest = WhoColors.LightSurfaceCard,
    surfaceContainerLow = WhoColors.LightSurface,
    surfaceContainer = WhoColors.LightSurfaceContainer,
    outline = WhoColors.LightOutline,
    error = WhoColors.Destructive,
    onError = WhoColors.LightOnPrimary,
)

val WhoShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun WhoTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = WhoLightColorScheme,
        typography = Typography,
        shapes = WhoShapes,
        content = content,
    )
}
