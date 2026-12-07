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

private val LightColorScheme = lightColorScheme(
    primary = PetrolTeal,
    onPrimary = Color.White,
    primaryContainer = PetrolTealContainer,
    onPrimaryContainer = OnPetrolTealContainer,
    secondary = MintSage,
    onSecondary = Color.White,
    secondaryContainer = MintSageContainer,
    onSecondaryContainer = OnMintSageContainer,
    tertiary = WarmCoral,
    onTertiary = Color.White,
    tertiaryContainer = WarmCoralContainer,
    onTertiaryContainer = OnWarmCoralContainer,
    background = AlabasterBg,
    onBackground = InkDark,
    surface = PureSurface,
    onSurface = InkDark,
    surfaceVariant = SoftSurfaceVariant,
    onSurfaceVariant = InkMuted,
    outline = OutlineMist,
    outlineVariant = Color(0xFFDEE9E9),
    error = DangerRed,
    onError = Color.White,
    errorContainer = DangerRedContainer,
    onErrorContainer = OnDangerRedContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = MintSageBright,
    onPrimary = OnPetrolTealContainer,
    primaryContainer = PetrolTeal,
    onPrimaryContainer = PetrolTealContainer,
    secondary = MintSage,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF144B44),
    onSecondaryContainer = MintSageContainer,
    tertiary = WarmCoralBright,
    onTertiary = OnWarmCoralContainer,
    tertiaryContainer = Color(0xFF5D2518),
    onTertiaryContainer = WarmCoralContainer,
    background = SlateNightBg,
    onBackground = InkLight,
    surface = SlateNightSurface,
    onSurface = InkLight,
    surfaceVariant = SlateNightSurfaceVariant,
    onSurfaceVariant = InkLightMuted,
    outline = OutlineDark,
    outlineVariant = Color(0xFF20363D),
    error = Color(0xFFFF897D),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = DangerRedContainer
)

val KindredShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KindredGuardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = KindredShapes,
        content = content
    )
}
