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

private val ResonaDarkColorScheme = darkColorScheme(
    primary = AmberPrimary,
    onPrimary = Color(0xFF1A1102),
    primaryContainer = BronzeContainer,
    onPrimaryContainer = BronzeOnContainer,
    secondary = AmberGlow,
    onSecondary = Color(0xFF231804),
    secondaryContainer = ObsidianSurfaceHighest,
    onSecondaryContainer = AlabasterInk,
    tertiary = SageVerified,
    onTertiary = Color(0xFF0A2416),
    tertiaryContainer = SageContainer,
    onTertiaryContainer = Color(0xFFBDE6CE),
    background = ObsidianCanvas,
    onBackground = AlabasterInk,
    surface = ObsidianSurface,
    onSurface = AlabasterInk,
    surfaceVariant = ObsidianSurfaceRaised,
    onSurfaceVariant = WarmStoneInk,
    surfaceContainerLowest = Color(0xFF090807),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceRaised,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF36302A),
    outline = ObsidianOutline,
    outlineVariant = ObsidianHairline,
    error = TerracottaError,
    onError = Color(0xFF2A0C06),
    errorContainer = TerracottaContainer,
    onErrorContainer = Color(0xFFFFCFC6),
)

private val ResonaLightColorScheme = lightColorScheme(
    primary = BurnishedAmber,
    onPrimary = Color.White,
    primaryContainer = BurnishedContainer,
    onPrimaryContainer = BurnishedOnContainer,
    secondary = Color(0xFF6B532F),
    onSecondary = Color.White,
    secondaryContainer = IvorySurfaceRaised,
    onSecondaryContainer = EspressoInk,
    tertiary = Color(0xFF2F6F4E),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD0EDDC),
    onTertiaryContainer = Color(0xFF0D2F1D),
    background = IvoryCanvas,
    onBackground = EspressoInk,
    surface = IvorySurface,
    onSurface = EspressoInk,
    surfaceVariant = IvorySurfaceRaised,
    onSurfaceVariant = WalnutInk,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = IvorySurface,
    surfaceContainer = IvorySurfaceRaised,
    surfaceContainerHigh = Color(0xFFDFD7CA),
    surfaceContainerHighest = Color(0xFFD5CCB9),
    outline = IvoryOutline,
    outlineVariant = Color(0xFFE3DCD1),
    error = Color(0xFFBA3F2A),
    onError = Color.White,
    errorContainer = Color(0xFFFCDCD5),
    onErrorContainer = Color(0xFF420D05),
)

val ResonaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

enum class AppThemeMode(val label: String) {
    OBSIDIAN("Obsidian Dark"),
    LIGHT("Warm Ivory"),
    SYSTEM("Follow System"),
}

@Composable
fun ResonaTheme(
    themeMode: AppThemeMode = AppThemeMode.OBSIDIAN,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        AppThemeMode.OBSIDIAN -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colors = if (useDark) ResonaDarkColorScheme else ResonaLightColorScheme

    MaterialTheme(
        colorScheme = colors,
        typography = ResonaTypography,
        shapes = ResonaShapes,
        content = content,
    )
}
