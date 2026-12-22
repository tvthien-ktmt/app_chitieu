package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ViNhoLightColorScheme = lightColorScheme(
    primary = BrandPrimary,
    onPrimary = BrandOnPrimary,
    primaryContainer = BrandPrimaryContainer,
    onPrimaryContainer = BrandPrimary,
    secondary = TextSecondary,
    onSecondary = CardSurface,
    secondaryContainer = ChipUnselectedBg,
    onSecondaryContainer = TextPrimary,
    background = AppBackground,
    onBackground = TextPrimary,
    surface = CardSurface,
    onSurface = TextPrimary,
    surfaceVariant = ChipUnselectedBg,
    onSurfaceVariant = TextSecondary,
    outline = DividerColor,
    outlineVariant = DividerColor,
    error = ExpenseRed,
    onError = CardSurface,
    errorContainer = ExpenseRedSoft,
    onErrorContainer = ExpenseRed,
)

private val ViNhoShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
)

@Composable
fun ViNhoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ViNhoLightColorScheme,
        typography = ViNhoTypography,
        shapes = ViNhoShapes,
        content = content,
    )
}
