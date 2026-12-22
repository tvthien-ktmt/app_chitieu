package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp

private val ViNhoLightColorScheme = lightColorScheme(
    primary = LightViNhoColors.brandPrimary,
    onPrimary = LightViNhoColors.brandOnPrimary,
    primaryContainer = LightViNhoColors.brandPrimaryContainer,
    onPrimaryContainer = LightViNhoColors.brandPrimary,
    secondary = LightViNhoColors.textSecondary,
    onSecondary = LightViNhoColors.cardSurface,
    secondaryContainer = LightViNhoColors.chipUnselectedBg,
    onSecondaryContainer = LightViNhoColors.textPrimary,
    background = LightViNhoColors.appBackground,
    onBackground = LightViNhoColors.textPrimary,
    surface = LightViNhoColors.cardSurface,
    onSurface = LightViNhoColors.textPrimary,
    surfaceVariant = LightViNhoColors.chipUnselectedBg,
    onSurfaceVariant = LightViNhoColors.textSecondary,
    surfaceContainerHigh = LightViNhoColors.cardSurface,
    surfaceContainerHighest = LightViNhoColors.chipUnselectedBg,
    outline = LightViNhoColors.dividerColor,
    outlineVariant = LightViNhoColors.dividerColor,
    error = LightViNhoColors.expenseRed,
    onError = LightViNhoColors.cardSurface,
    errorContainer = LightViNhoColors.expenseRedSoft,
    onErrorContainer = LightViNhoColors.expenseRed,
)

private val ViNhoDarkColorScheme = darkColorScheme(
    primary = DarkViNhoColors.brandPrimary,
    onPrimary = DarkViNhoColors.brandOnPrimary,
    primaryContainer = DarkViNhoColors.brandPrimaryContainer,
    onPrimaryContainer = DarkViNhoColors.brandPrimary,
    secondary = DarkViNhoColors.textSecondary,
    onSecondary = DarkViNhoColors.cardSurface,
    secondaryContainer = DarkViNhoColors.chipUnselectedBg,
    onSecondaryContainer = DarkViNhoColors.textPrimary,
    background = DarkViNhoColors.appBackground,
    onBackground = DarkViNhoColors.textPrimary,
    surface = DarkViNhoColors.cardSurface,
    onSurface = DarkViNhoColors.textPrimary,
    surfaceVariant = DarkViNhoColors.chipUnselectedBg,
    onSurfaceVariant = DarkViNhoColors.textSecondary,
    surfaceContainerHigh = DarkViNhoColors.cardSurface,
    surfaceContainerHighest = DarkViNhoColors.chipUnselectedBg,
    outline = DarkViNhoColors.dividerColor,
    outlineVariant = DarkViNhoColors.dividerColor,
    error = DarkViNhoColors.expenseRed,
    onError = DarkViNhoColors.brandOnPrimary,
    errorContainer = DarkViNhoColors.expenseRedSoft,
    onErrorContainer = DarkViNhoColors.expenseRed,
)

private val ViNhoShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
)

@Composable
fun ViNhoTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkViNhoColors else LightViNhoColors
    val colorScheme = if (darkTheme) ViNhoDarkColorScheme else ViNhoLightColorScheme
    CompositionLocalProvider(LocalViNhoColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ViNhoTypography,
            shapes = ViNhoShapes,
            content = content,
        )
    }
}
