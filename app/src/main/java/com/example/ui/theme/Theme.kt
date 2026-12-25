package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = BotanicalOlive,
    onPrimary = Color.White,
    primaryContainer = SageMintContainer,
    onPrimaryContainer = OnSageMintContainer,
    secondary = Terracotta,
    onSecondary = Color.White,
    secondaryContainer = TerracottaSoft,
    onSecondaryContainer = OnTerracottaSoft,
    tertiary = SaffronAmber,
    onTertiary = Color.White,
    tertiaryContainer = SaffronSoft,
    onTertiaryContainer = Color(0xFF4F3404),
    background = AlabasterCanvas,
    onBackground = InkPrimary,
    surface = AlabasterCanvas,
    onSurface = InkPrimary,
    surfaceVariant = AlabasterSurface,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = CardWhite,
    surfaceContainerLow = Color(0xFFF7F3EC),
    surfaceContainer = AlabasterSurface,
    surfaceContainerHigh = Color(0xFFECE6DA),
    outline = WarmOutline,
    outlineVariant = WarmOutlineVariant,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF691813)
)

private val DarkColors = darkColorScheme(
    primary = BotanicalOliveDark,
    onPrimary = Color(0xFF0A3222),
    primaryContainer = SageMintContainerDark,
    onPrimaryContainer = Color(0xFFC1EAD4),
    secondary = Color(0xFFF5A37B),
    onSecondary = Color(0xFF4E1B06),
    secondaryContainer = Color(0xFF5C2812),
    onSecondaryContainer = Color(0xFFFFDBC9),
    tertiary = Color(0xFFF0C66B),
    onTertiary = Color(0xFF3E2900),
    tertiaryContainer = Color(0xFF4F3809),
    onTertiaryContainer = Color(0xFFFCE2A7),
    background = ForestNight,
    onBackground = MistText,
    surface = ForestNight,
    onSurface = MistText,
    surfaceVariant = ForestSurface,
    onSurfaceVariant = MistSecondary,
    surfaceContainerLowest = ForestCard,
    surfaceContainerLow = ForestSurface,
    surfaceContainer = ForestCard,
    surfaceContainerHigh = Color(0xFF24362D),
    outline = ForestOutline,
    outlineVariant = Color(0xFF25352C),
    error = ErrorDark,
    onError = Color(0xFF5A110E),
    errorContainer = Color(0xFF7D231D),
    onErrorContainer = Color(0xFFFFDAD6)
)

val NutriShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NutriClaraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = NutriTypography,
        shapes = NutriShapes,
        content = content
    )
}
