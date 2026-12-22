package com.eaz.gatedrive.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

private val LightScheme = lightColorScheme(
    primary = LightPortfolioColors.accent,
    onPrimary = LightPortfolioColors.textOnAccent,
    primaryContainer = LightPortfolioColors.accentSoft,
    onPrimaryContainer = LightPortfolioColors.accentText,
    secondary = LightPortfolioColors.textSecondary,
    onSecondary = LightPortfolioColors.bgSurface,
    secondaryContainer = LightPortfolioColors.bgSurface2,
    onSecondaryContainer = LightPortfolioColors.textPrimary,
    background = LightPortfolioColors.bgCanvas,
    onBackground = LightPortfolioColors.textPrimary,
    surface = LightPortfolioColors.bgSurface,
    onSurface = LightPortfolioColors.textPrimary,
    surfaceVariant = LightPortfolioColors.bgSurface2,
    onSurfaceVariant = LightPortfolioColors.textSecondary,
    outline = LightPortfolioColors.borderMuted,
    outlineVariant = LightPortfolioColors.borderSubtle,
    error = LightPortfolioColors.error,
    errorContainer = LightPortfolioColors.errorSoft,
    onErrorContainer = LightPortfolioColors.error
)

private val DarkScheme = darkColorScheme(
    primary = DarkPortfolioColors.accent,
    onPrimary = DarkPortfolioColors.textOnAccent,
    primaryContainer = DarkPortfolioColors.accentSoft,
    onPrimaryContainer = DarkPortfolioColors.accentText,
    secondary = DarkPortfolioColors.textSecondary,
    onSecondary = DarkPortfolioColors.bgSurface,
    secondaryContainer = DarkPortfolioColors.bgSurface2,
    onSecondaryContainer = DarkPortfolioColors.textPrimary,
    background = DarkPortfolioColors.bgCanvas,
    onBackground = DarkPortfolioColors.textPrimary,
    surface = DarkPortfolioColors.bgSurface,
    onSurface = DarkPortfolioColors.textPrimary,
    surfaceVariant = DarkPortfolioColors.bgSurface2,
    onSurfaceVariant = DarkPortfolioColors.textSecondary,
    outline = DarkPortfolioColors.borderMuted,
    outlineVariant = DarkPortfolioColors.borderSubtle,
    error = DarkPortfolioColors.error,
    errorContainer = DarkPortfolioColors.errorSoft,
    onErrorContainer = DarkPortfolioColors.error
)

@Composable
fun EazGDriveTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val portfolioColors = if (isDark) DarkPortfolioColors else LightPortfolioColors
    val colorScheme = if (isDark) DarkScheme else LightScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    CompositionLocalProvider(LocalPortfolioColors provides portfolioColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PortfolioTypography,
            content = content
        )
    }
}
