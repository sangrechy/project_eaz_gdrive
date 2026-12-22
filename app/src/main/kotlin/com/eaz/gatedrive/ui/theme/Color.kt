package com.eaz.gatedrive.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Portfolio Design Tokens — Paper & Ink (Light) / Flat Carbon (Dark)
 * Zero gradients, zero glows, crisp 1dp hairline borders.
 */
@Immutable
data class PortfolioColors(
    val bgCanvas: Color,
    val bgSurface: Color,
    val bgSurface2: Color,
    val bgElevated: Color,
    val textHeading: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val textOnAccent: Color,
    val borderSubtle: Color,
    val borderMuted: Color,
    val borderOutline: Color,
    val accent: Color,
    val accentHover: Color,
    val accentSoft: Color,
    val accentText: Color,
    val success: Color,
    val successSoft: Color,
    val error: Color,
    val errorSoft: Color
)

val LightPortfolioColors = PortfolioColors(
    bgCanvas = Color(0xFFFAF9F6),
    bgSurface = Color(0xFFFFFFFF),
    bgSurface2 = Color(0xFFF3F2EE),
    bgElevated = Color(0xFFFFFFFF),
    textHeading = Color(0xFF18181B),
    textPrimary = Color(0xFF27272A),
    textSecondary = Color(0xFF52525B),
    textMuted = Color(0xFF71717A),
    textOnAccent = Color(0xFFFFFFFF),
    borderSubtle = Color(0xFFE4E4E7),
    borderMuted = Color(0xFFD4D4D8),
    borderOutline = Color(0xFFA1A1AA),
    accent = Color(0xFF1E40AF),
    accentHover = Color(0xFF1E3A8A),
    accentSoft = Color(0xFFEFF6FF),
    accentText = Color(0xFF1E40AF),
    success = Color(0xFF15803D),
    successSoft = Color(0xFFF0FDF4),
    error = Color(0xFFB91C1C),
    errorSoft = Color(0xFFFEF2F2)
)

val DarkPortfolioColors = PortfolioColors(
    bgCanvas = Color(0xFF141416),
    bgSurface = Color(0xFF1C1C1F),
    bgSurface2 = Color(0xFF242428),
    bgElevated = Color(0xFF27272C),
    textHeading = Color(0xFFF4F4F5),
    textPrimary = Color(0xFFE4E4E7),
    textSecondary = Color(0xFFA1A1AA),
    textMuted = Color(0xFF71717A),
    textOnAccent = Color(0xFFFFFFFF),
    borderSubtle = Color(0xFF27272A),
    borderMuted = Color(0xFF3F3F46),
    borderOutline = Color(0xFF52525B),
    accent = Color(0xFF3B82F6),
    accentHover = Color(0xFF2563EB),
    accentSoft = Color(0x1F3B82F6),
    accentText = Color(0xFF60A5FA),
    success = Color(0xFF4ADE80),
    successSoft = Color(0x1F22C55E),
    error = Color(0xFFF87171),
    errorSoft = Color(0x1FEF4444)
)

val LocalPortfolioColors = staticCompositionLocalOf { LightPortfolioColors }
