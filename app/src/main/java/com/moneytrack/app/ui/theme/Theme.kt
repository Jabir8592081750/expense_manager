package com.moneytrack.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val WarnAmber = Color(0xFFFFB74D)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF262626),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFBDBDBD),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF2E2E2E),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFFE0E0E0),
    tertiaryContainer = Color(0xFF1E1E1E),
    onTertiaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF2A2A2A),
    onSurfaceVariant = Color(0xFF9E9E9E),
    surfaceContainerLowest = Color(0xFF050505),
    surfaceContainerLow = Color(0xFF121212),
    surfaceContainer = Color(0xFF161616),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF242424),
    outline = Color(0xFF3A3A3A),
    outlineVariant = Color(0xFF262626),
    error = Color(0xFFFF8A80),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF000000),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6E6E6),
    onPrimaryContainer = Color(0xFF000000),
    secondary = Color(0xFF424242),
    secondaryContainer = Color(0xFFE0E0E0),
    onSecondaryContainer = Color(0xFF000000),
    tertiary = Color(0xFF212121),
    tertiaryContainer = Color(0xFFEDEDED),
    onTertiaryContainer = Color(0xFF000000),
    background = Color(0xFFF4F4F4),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFF4F4F4),
    onSurface = Color(0xFF0A0A0A),
    surfaceVariant = Color(0xFFE3E3E3),
    onSurfaceVariant = Color(0xFF616161),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF9F9F9),
    surfaceContainerHigh = Color(0xFFF0F0F0),
    surfaceContainerHighest = Color(0xFFE8E8E8),
    outline = Color(0xFFBDBDBD),
    outlineVariant = Color(0xFFE0E0E0),
)

data class MoneyColors(val dark: Boolean, val income: Color, val expense: Color)

val LocalMoneyColors = staticCompositionLocalOf { MoneyColors(true, Color(0xFF7CD992), Color(0xFFFF8A80)) }

/** The signature black gradient used for hero cards in both light and dark mode. */
val HeroGradient = Brush.linearGradient(listOf(Color(0xFF3A3A3A), Color(0xFF151515), Color(0xFF000000)))
val HeroGradientAlt = Brush.linearGradient(listOf(Color(0xFF000000), Color(0xFF1F1F1F), Color(0xFF4A4A4A)))

@Composable
fun cardGradient(): Brush =
    if (LocalMoneyColors.current.dark) Brush.verticalGradient(listOf(Color(0xFF1A1A1A), Color(0xFF101010)))
    else Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF7F7F7)))

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

private val base = Typography()
private val AppTypography = base.copy(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(letterSpacing = 0.5.sp),
)

@Composable
fun MoneyTheme(mode: String = "dark", content: @Composable () -> Unit) {
    val dark = when (mode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }
    val colors = if (dark) MoneyColors(true, Color(0xFF7CD992), Color(0xFFFF8A80))
    else MoneyColors(false, Color(0xFF1B873F), Color(0xFFC62828))
    CompositionLocalProvider(LocalMoneyColors provides colors) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

@Composable
fun incomeColor(): Color = LocalMoneyColors.current.income

@Composable
fun expenseColor(): Color = LocalMoneyColors.current.expense

/** Text on top of the hero gradient. */
val OnHero = Color.White
val OnHeroMuted = Color(0xFFB0B0B0)
val HeroIncome = Color(0xFF8CE99A)
val HeroExpense = Color(0xFFFF9E9E)
