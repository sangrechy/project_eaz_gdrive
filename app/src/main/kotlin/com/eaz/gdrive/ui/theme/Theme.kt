package com.eaz.gdrive.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class ThemeMode(val label: String) {
    SYSTEM("Auto"), LIGHT("Light"), DARK("Dark")
}

private fun scheme(c: PortfolioColors, dark: Boolean) =
    if (dark) {
        darkColorScheme(
            primary = c.accent, onPrimary = c.textOnAccent,
            primaryContainer = c.accentSoft, onPrimaryContainer = c.accentText,
            secondary = c.textSecondary, onSecondary = c.bgSurface,
            background = c.bgCanvas, onBackground = c.textPrimary,
            surface = c.bgSurface, onSurface = c.textPrimary,
            surfaceVariant = c.bgSurface2, onSurfaceVariant = c.textSecondary,
            surfaceContainer = c.bgSurface, surfaceContainerHigh = c.bgElevated,
            outline = c.borderMuted, outlineVariant = c.borderSubtle,
            error = c.error, errorContainer = c.errorSoft, onErrorContainer = c.error
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = c.textOnAccent,
            primaryContainer = c.accentSoft, onPrimaryContainer = c.accentText,
            secondary = c.textSecondary, onSecondary = c.bgSurface,
            background = c.bgCanvas, onBackground = c.textPrimary,
            surface = c.bgSurface, onSurface = c.textPrimary,
            surfaceVariant = c.bgSurface2, onSurfaceVariant = c.textSecondary,
            surfaceContainer = c.bgSurface, surfaceContainerHigh = c.bgElevated,
            outline = c.borderMuted, outlineVariant = c.borderSubtle,
            error = c.error, errorContainer = c.errorSoft, onErrorContainer = c.error
        )
    }

@Composable
fun EazGDriveTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dark) DarkPortfolioColors else LightPortfolioColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
            if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        }
    }

    CompositionLocalProvider(LocalPortfolioColors provides colors) {
        MaterialTheme(
            colorScheme = scheme(colors, dark),
            typography = EazTypography,
            content = content
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
