package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalLiquidGlassLightMode = staticCompositionLocalOf { false }
val LocalGeminiBlueMode = staticCompositionLocalOf { false }
val LocalGeminiBlueIntensity = staticCompositionLocalOf { 0.85f }
val LocalGlassOpacityBoost = staticCompositionLocalOf { 0.14f }

private val RamsesDarkColorScheme = darkColorScheme(
    primary = LiquidGlassSemiWhite,
    onPrimary = Color.Black,
    primaryContainer = RamsesCobaltBlue,
    onPrimaryContainer = LiquidGlassSemiWhite,
    secondary = LiquidGlassFrostTint,
    onSecondary = Color.Black,
    secondaryContainer = RamsesDeepLapis,
    onSecondaryContainer = Color(0xFFE4E4E7),
    tertiary = RamsesGoldLight,
    onTertiary = Color.Black,
    background = Color.Black,
    onBackground = TextPrimary,
    surface = RamsesLapisSurface,
    onSurface = TextPrimary,
    surfaceVariant = RamsesCobaltBlue,
    onSurfaceVariant = TextSecondary,
    outline = LiquidGlassRimSoft,
    outlineVariant = RamsesBorder
)

private val GeminiDarkColorScheme = darkColorScheme(
    primary = GeminiAzureAccent,
    onPrimary = Color(0xFF041024),
    primaryContainer = GeminiCobaltElevated,
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = GeminiIceBlue,
    onSecondary = Color(0xFF041024),
    secondaryContainer = GeminiSapphireSurface,
    onSecondaryContainer = Color(0xFFEFF6FF),
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF041024),
    background = GeminiDeepMidnight,
    onBackground = Color(0xFFF8FAFC),
    surface = GeminiSapphireSurface,
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = GeminiCobaltElevated,
    onSurfaceVariant = Color(0xFFBFDBFE),
    outline = Color(0x7060A5FA),
    outlineVariant = Color(0x523B82F6)
)

private val RamsesLightColorScheme = lightColorScheme(
    primary = Color(0xFF18181B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF4F4F5),
    onPrimaryContainer = Color(0xFF09090B),
    secondary = Color(0xFF3F3F46),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E4E7),
    onSecondaryContainer = Color(0xFF18181B),
    tertiary = Color(0xFF52525B),
    onTertiary = Color.White,
    background = Color(0xFFF4F4F6),
    onBackground = Color(0xFF09090B),
    surface = Color(0xFFFAFAFC),
    onSurface = Color(0xFF09090B),
    surfaceVariant = Color(0xFFEAEAEF),
    onSurfaceVariant = Color(0xFF52525B),
    outline = Color(0x6618181B),
    outlineVariant = Color(0x4D71717A)
)

private val GeminiLightColorScheme = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF0F172A),
    secondary = Color(0xFF2563EB),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0ECFF),
    onSecondaryContainer = Color(0xFF0F172A),
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    background = GeminiLightCanvas,
    onBackground = Color(0xFF0B152B),
    surface = Color(0xFFF7FAFF),
    onSurface = Color(0xFF0B152B),
    surfaceVariant = Color(0xFFE0EBFF),
    onSurfaceVariant = Color(0xFF334155),
    outline = Color(0x702563EB),
    outlineVariant = Color(0x5260A5FA)
)

object LiquidGlassPalette {
    @Composable
    fun primaryText(): Color {
        val isLight = LocalLiquidGlassLightMode.current
        val isGeminiBlue = LocalGeminiBlueMode.current
        return when {
            isLight && isGeminiBlue -> Color(0xFF0A162E)
            isLight -> Color(0xFF09090B)
            isGeminiBlue -> Color(0xFFF8FAFC)
            else -> Color(0xFFFAFAFA)
        }
    }

    @Composable
    fun secondaryText(): Color {
        val isLight = LocalLiquidGlassLightMode.current
        val isGeminiBlue = LocalGeminiBlueMode.current
        return when {
            isLight && isGeminiBlue -> Color(0xFF334E7B)
            isLight -> Color(0xFF52525B)
            isGeminiBlue -> Color(0xFFB6CCF5)
            else -> Color(0xFFA1A1AA)
        }
    }

    @Composable
    fun accentGold(): Color {
        val isLight = LocalLiquidGlassLightMode.current
        val isGeminiBlue = LocalGeminiBlueMode.current
        return when {
            isGeminiBlue && isLight -> Color(0xFF1D4ED8)
            isGeminiBlue -> GeminiAzureAccent
            isLight -> Color(0xFF18181B)
            else -> Color(0xFFF3F4F6)
        }
    }

    @Composable
    fun accentCyan(): Color {
        val isLight = LocalLiquidGlassLightMode.current
        val isGeminiBlue = LocalGeminiBlueMode.current
        return when {
            isGeminiBlue && isLight -> Color(0xFF0284C7)
            isGeminiBlue -> Color(0xFF38BDF8)
            isLight -> Color(0xFF27272A)
            else -> Color(0xFFE5E7EB)
        }
    }

    @Composable
    fun accentSapphire(): Color {
        val isLight = LocalLiquidGlassLightMode.current
        val isGeminiBlue = LocalGeminiBlueMode.current
        return when {
            isGeminiBlue && isLight -> Color(0xFF1E40AF)
            isGeminiBlue -> GeminiIceBlue
            isLight -> Color(0xFF18181B)
            else -> Color(0xFFF4F4F5)
        }
    }

    @Composable
    fun semiWhiteFrame(): Color {
        val isLight = LocalLiquidGlassLightMode.current
        val isGeminiBlue = LocalGeminiBlueMode.current
        return when {
            isGeminiBlue && isLight -> Color(0xCCBFDBFE)
            isGeminiBlue -> Color(0x9993C5FD)
            isLight -> Color(0xB8FFFFFF)
            else -> Color(0x88F3F4F6)
        }
    }

    @Composable
    fun softChipBackground(): Color {
        val isLight = LocalLiquidGlassLightMode.current
        val isGeminiBlue = LocalGeminiBlueMode.current
        return when {
            isGeminiBlue && isLight -> Color(0x281D4ED8)
            isGeminiBlue -> Color(0x421E40AF)
            isLight -> Color(0x1F09090B)
            else -> Color.White.copy(alpha = 0.12f)
        }
    }

    @Composable
    fun subtleDivider(): Color {
        val isLight = LocalLiquidGlassLightMode.current
        val isGeminiBlue = LocalGeminiBlueMode.current
        return when {
            isGeminiBlue && isLight -> Color(0x291D4ED8)
            isGeminiBlue -> Color(0x2E93C5FD)
            isLight -> Color(0x1F09090B)
            else -> Color.White.copy(alpha = 0.12f)
        }
    }
}

@Composable
fun RamsesTheme(
    darkTheme: Boolean = true,
    geminiBlueMode: Boolean = false,
    geminiBlueIntensity: Float = 0.85f,
    glassOpacityBoost: Float = 0.14f,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        darkTheme && geminiBlueMode -> GeminiDarkColorScheme
        darkTheme -> RamsesDarkColorScheme
        geminiBlueMode -> GeminiLightColorScheme
        else -> RamsesLightColorScheme
    }
    CompositionLocalProvider(
        LocalLiquidGlassLightMode provides !darkTheme,
        LocalGeminiBlueMode provides geminiBlueMode,
        LocalGeminiBlueIntensity provides geminiBlueIntensity.coerceIn(0.3f, 1f),
        LocalGlassOpacityBoost provides glassOpacityBoost.coerceIn(0f, 0.35f)
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
