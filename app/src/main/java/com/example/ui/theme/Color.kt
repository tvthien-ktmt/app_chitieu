package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class ViNhoColors(
    val appBackground: Color,
    val cardSurface: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val brandPrimary: Color,
    val brandPrimaryContainer: Color,
    val brandOnPrimary: Color,
    val incomeGreen: Color,
    val incomeGreenSoft: Color,
    val expenseRed: Color,
    val expenseRedSoft: Color,
    val warningOrange: Color,
    val warningOrangeSoft: Color,
    val dividerColor: Color,
    val trackColor: Color,
    val chipUnselectedBg: Color,
    val isDark: Boolean,
)

val LightViNhoColors = ViNhoColors(
    appBackground = Color(0xFFF5F6F8),
    cardSurface = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF17202A),
    textSecondary = Color(0xFF6B7280),
    brandPrimary = Color(0xFF2563EB),
    brandPrimaryContainer = Color(0xFFDBEAFE),
    brandOnPrimary = Color(0xFFFFFFFF),
    incomeGreen = Color(0xFF15803D),
    incomeGreenSoft = Color(0xFFDCFCE7),
    expenseRed = Color(0xFFDC2626),
    expenseRedSoft = Color(0xFFFEE2E2),
    warningOrange = Color(0xFFD97706),
    warningOrangeSoft = Color(0xFFFEF3C7),
    dividerColor = Color(0xFFE5E7EB),
    trackColor = Color(0xFFE5E7EB),
    chipUnselectedBg = Color(0xFFF3F4F6),
    isDark = false,
)

val DarkViNhoColors = ViNhoColors(
    appBackground = Color(0xFF111418),
    cardSurface = Color(0xFF1B1F26),
    textPrimary = Color(0xFFF1F3F5),
    textSecondary = Color(0xFFA0A8B4),
    brandPrimary = Color(0xFF60A5FA),
    brandPrimaryContainer = Color(0xFF1E3A5F),
    brandOnPrimary = Color(0xFF0B1220),
    incomeGreen = Color(0xFF4ADE80),
    incomeGreenSoft = Color(0xFF123022),
    expenseRed = Color(0xFFF87171),
    expenseRedSoft = Color(0xFF3A1A1D),
    warningOrange = Color(0xFFFBBF24),
    warningOrangeSoft = Color(0xFF3A2B12),
    dividerColor = Color(0xFF2A313C),
    trackColor = Color(0xFF2A313C),
    chipUnselectedBg = Color(0xFF242A34),
    isDark = true,
)

val LocalViNhoColors = staticCompositionLocalOf { LightViNhoColors }

val AppBackground: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.appBackground

val CardSurface: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.cardSurface

val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.textPrimary

val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.textSecondary

val BrandPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.brandPrimary

val BrandPrimaryContainer: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.brandPrimaryContainer

val BrandOnPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.brandOnPrimary

val IncomeGreen: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.incomeGreen

val IncomeGreenSoft: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.incomeGreenSoft

val ExpenseRed: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.expenseRed

val ExpenseRedSoft: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.expenseRedSoft

val WarningOrange: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.warningOrange

val WarningOrangeSoft: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.warningOrangeSoft

val DividerColor: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.dividerColor

val TrackColor: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.trackColor

val ChipUnselectedBg: Color
    @Composable @ReadOnlyComposable get() = LocalViNhoColors.current.chipUnselectedBg
