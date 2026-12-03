package com.pleurbebe.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val ColorOutlineLight = androidx.compose.ui.graphics.Color(0xFFD8CBAE)
private val ColorOutlineDark = androidx.compose.ui.graphics.Color(0xFF5A5A49)

private val LightColors = lightColorScheme(
    primary = ArmyGreen,
    onPrimary = IvorySurface,
    primaryContainer = Sage,
    onPrimaryContainer = ArmyGreenDark,
    secondary = Gold,
    onSecondary = Black,
    secondaryContainer = GoldLight,
    onSecondaryContainer = Black,
    tertiary = Black,
    onTertiary = IvorySurface,
    error = GoldDeep,
    onError = IvorySurface,
    errorContainer = GoldLight,
    onErrorContainer = Black,
    background = Ivory,
    onBackground = Ink,
    surface = IvorySurface,
    onSurface = Ink,
    surfaceVariant = WarmVariant,
    onSurfaceVariant = MutedInk,
    outline = Gold,
    outlineVariant = ColorOutlineLight
)

private val DarkColors = darkColorScheme(
    primary = NightGold,
    onPrimary = NightBackground,
    primaryContainer = NightArmyContainer,
    onPrimaryContainer = NightInk,
    secondary = NightSage,
    onSecondary = NightBackground,
    secondaryContainer = NightArmyContainer,
    onSecondaryContainer = NightInk,
    tertiary = NightInk,
    onTertiary = NightBackground,
    error = NightGold,
    onError = NightBackground,
    errorContainer = NightGoldContainer,
    onErrorContainer = NightGoldContent,
    background = NightBackground,
    onBackground = NightInk,
    surface = NightSurface,
    onSurface = NightInk,
    surfaceVariant = NightVariant,
    onSurfaceVariant = NightMuted,
    outline = NightGold,
    outlineVariant = ColorOutlineDark
)

@Composable
fun PleurBebeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
