package com.example.ui.components

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.example.ui.theme.GeminiAzureAccent
import com.example.ui.theme.GeminiElectricBlue
import com.example.ui.theme.GeminiIceBlue
import com.example.ui.theme.LiquidGlassFrostTint
import com.example.ui.theme.LiquidGlassSemiWhite
import com.example.ui.theme.LocalGeminiBlueIntensity
import com.example.ui.theme.LocalGeminiBlueMode
import com.example.ui.theme.LocalGlassOpacityBoost
import com.example.ui.theme.LocalLiquidGlassLightMode

/**
 * Apple Liquid Glass Visual System supporting both Pure Obsidian Ramses mode and
 * Rich Bluish Sapphire Gemini mode, plus opaque-frosted modal surfaces that prevent bleed-through.
 */
object LiquidGlassDefaults {
    val PillShape = RoundedCornerShape(999.dp)
    val CardShape = RoundedCornerShape(24.dp)
    val LargeCardShape = RoundedCornerShape(28.dp)
    val CompactCardShape = RoundedCornerShape(18.dp)

    val GlassBaseTop = Color(0x4D202025)
    val GlassBaseBottom = Color(0x3D070709)

    val GlassElevatedTop = Color(0x6127272E)
    val GlassElevatedBottom = Color(0x5209090C)

    val GlassDarkTop = Color(0x8816161A)
    val GlassDarkBottom = Color(0x78050507)

    val SpecularBorderBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.56f),
            LiquidGlassSemiWhite.copy(alpha = 0.28f),
            Color.White.copy(alpha = 0.09f),
            LiquidGlassFrostTint.copy(alpha = 0.34f)
        )
    )

    fun tintedGlassBorder(tint: Color, secondaryTint: Color = Color.White): Brush =
        Brush.linearGradient(
            colors = listOf(
                secondaryTint.copy(alpha = 0.54f),
                tint.copy(alpha = 0.32f),
                Color.White.copy(alpha = 0.10f),
                tint.copy(alpha = 0.26f)
            )
        )
}

@Composable
fun Modifier.liquidGlassSurface(
    shape: Shape = LiquidGlassDefaults.CardShape,
    tintColor: Color = LiquidGlassSemiWhite,
    topAlpha: Float = 0.22f,
    bottomAlpha: Float = 0.09f,
    borderWidth: Dp = 1.dp,
    elevated: Boolean = false,
    shadowElevation: Dp = 0.dp
): Modifier {
    val isLight = LocalLiquidGlassLightMode.current
    val isGeminiBlue = LocalGeminiBlueMode.current
    val blueIntensity = LocalGeminiBlueIntensity.current
    val opacityBoost = LocalGlassOpacityBoost.current

    val effectiveTint = if (isGeminiBlue && tintColor == LiquidGlassSemiWhite) {
        GeminiAzureAccent
    } else {
        tintColor
    }

    val fillBrush = when {
        isLight && isGeminiBlue -> Brush.verticalGradient(
            colors = listOf(
                lerp(Color(0xFFF7FAFF), Color(0xFFE3EEFF), blueIntensity * 0.45f)
                    .copy(alpha = (if (elevated) 0.94f else 0.88f).coerceAtMost(0.98f)),
                Color(0xFFE8F1FF).copy(alpha = (topAlpha * 0.50f + 0.38f + opacityBoost * 0.3f).coerceIn(0.45f, 0.85f)),
                Color(0xFFD8E7FE).copy(alpha = (if (elevated) 0.92f else 0.84f).coerceAtMost(0.97f))
            )
        )
        isLight -> Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (if (elevated) 0.93f else 0.86f).coerceAtMost(0.98f)),
                Color(0xFFF1F1F5).copy(alpha = (topAlpha * 0.45f + 0.32f + opacityBoost * 0.3f).coerceIn(0.36f, 0.78f)),
                Color(0xFFE5E5EB).copy(alpha = (if (elevated) 0.90f else 0.82f).coerceAtMost(0.96f))
            )
        )
        isGeminiBlue -> Brush.verticalGradient(
            colors = listOf(
                lerp(
                    Color(0xFF15223B),
                    Color(0xFF143163),
                    blueIntensity
                ).copy(alpha = (topAlpha + 0.42f + opacityBoost).coerceIn(0.60f, 0.94f)),
                GeminiElectricBlue.copy(alpha = (0.14f + blueIntensity * 0.10f).coerceIn(0.12f, 0.28f)),
                lerp(
                    Color(0xFF071022),
                    Color(0xFF091A3A),
                    blueIntensity
                ).copy(alpha = (bottomAlpha + 0.68f + opacityBoost * 0.4f).coerceIn(0.76f, 0.96f))
            )
        )
        else -> Brush.verticalGradient(
            colors = listOf(
                if (elevated) Color(0xFF202026).copy(alpha = (topAlpha + 0.34f + opacityBoost).coerceIn(0.48f, 0.92f))
                else Color(0xFF16161B).copy(alpha = (topAlpha + 0.28f + opacityBoost).coerceIn(0.42f, 0.88f)),
                effectiveTint.copy(alpha = (topAlpha * 0.20f).coerceIn(0.04f, 0.16f)),
                Color(0xFF07070A).copy(alpha = (bottomAlpha + 0.58f + opacityBoost * 0.3f).coerceIn(0.65f, 0.95f))
            )
        )
    }

    val borderBrush = when {
        isLight && isGeminiBlue -> Brush.linearGradient(
            colors = listOf(
                Color.White,
                GeminiIceBlue.copy(alpha = 0.75f),
                GeminiElectricBlue.copy(alpha = 0.36f),
                Color.White.copy(alpha = 0.85f)
            )
        )
        isLight -> Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.98f),
                Color(0xFFD4D4D8).copy(alpha = 0.56f),
                Color(0xFFA1A1AA).copy(alpha = 0.34f),
                Color.White.copy(alpha = 0.74f)
            )
        )
        isGeminiBlue -> Brush.linearGradient(
            colors = listOf(
                GeminiIceBlue.copy(alpha = if (elevated) 0.72f else 0.52f),
                GeminiAzureAccent.copy(alpha = 0.38f),
                Color(0xFF38BDF8).copy(alpha = 0.18f),
                effectiveTint.copy(alpha = if (elevated) 0.48f else 0.32f)
            )
        )
        else -> Brush.linearGradient(
            colors = listOf(
                Color(0xFFF8FAFC).copy(alpha = if (elevated) 0.56f else 0.40f),
                Color(0xFFE5E7EB).copy(alpha = 0.26f),
                Color.White.copy(alpha = 0.10f),
                effectiveTint.copy(alpha = if (elevated) 0.32f else 0.22f)
            )
        )
    }

    return this
        .then(if (shadowElevation > 0.dp) Modifier.shadow(shadowElevation, shape, clip = false) else Modifier)
        .clip(shape)
        .background(fillBrush)
        .drawBehind {
            val sheenHeight = (size.height * 0.42f).coerceAtMost(68f)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        (if (isGeminiBlue && !isLight) GeminiIceBlue else Color.White).copy(
                            alpha = when {
                                isLight -> 0.50f
                                isGeminiBlue -> 0.14f
                                elevated -> 0.12f
                                else -> 0.08f
                            }
                        ),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = sheenHeight
                ),
                cornerRadius = CornerRadius(32f, 32f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (isGeminiBlue && !isLight) GeminiAzureAccent else Color.White)
                            .copy(alpha = if (isLight) 0.16f else 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.15f, 0f),
                    radius = (size.width * 0.65f).coerceAtLeast(1f)
                ),
                radius = (size.width * 0.65f).coerceAtLeast(1f),
                center = Offset(size.width * 0.15f, 0f)
            )
        }
        .border(width = borderWidth, brush = borderBrush, shape = shape)
}

/**
 * High-density opaque-frosted surface for action cards inside popups, plus-menus, and model pickers.
 * Guarantees crisp bold contrast with zero background bleed-through.
 */
@Composable
fun Modifier.denseOptionCardSurface(
    accentColor: Color,
    isSelected: Boolean = false,
    shape: Shape = RoundedCornerShape(18.dp),
    borderWidth: Dp = if (isSelected) 1.5.dp else 1.1.dp
): Modifier {
    val isLight = LocalLiquidGlassLightMode.current
    val isGeminiBlue = LocalGeminiBlueMode.current

    val fillBrush = if (isLight) {
        val topBase = lerp(Color(0xFFFFFFFF), accentColor, if (isSelected) 0.18f else 0.11f)
        val midBase = lerp(Color(0xFFF3F6FC), accentColor, if (isSelected) 0.14f else 0.08f)
        val bottomBase = lerp(Color(0xFFE7EEF9), accentColor, if (isSelected) 0.18f else 0.10f)
        Brush.verticalGradient(listOf(topBase, midBase, bottomBase))
    } else {
        val darkAnchorTop = if (isGeminiBlue) Color(0xFF102246) else Color(0xFF191B24)
        val darkAnchorBot = if (isGeminiBlue) Color(0xFF0A1630) else Color(0xFF11131B)
        val topMix = lerp(darkAnchorTop, accentColor, if (isSelected) 0.30f else 0.18f).copy(alpha = 0.97f)
        val midMix = lerp(darkAnchorTop, accentColor, if (isSelected) 0.22f else 0.12f).copy(alpha = 0.96f)
        val botMix = lerp(darkAnchorBot, accentColor, if (isSelected) 0.20f else 0.10f).copy(alpha = 0.98f)
        Brush.verticalGradient(listOf(topMix, midMix, botMix))
    }

    val borderBrush = Brush.linearGradient(
        colors = listOf(
            accentColor.copy(alpha = if (isSelected) 0.92f else 0.62f),
            (if (isLight) Color(0xFFFFFFFF) else accentColor.copy(alpha = 0.45f)),
            accentColor.copy(alpha = if (isSelected) 0.80f else 0.42f)
        )
    )

    return this
        .clip(shape)
        .background(fillBrush)
        .border(width = borderWidth, brush = borderBrush, shape = shape)
}

/**
 * Ultra-dense Apple Frosted Glass surface specifically designed for modal dialogs,
 * Plus action sheets, and Model Selectors. Completely blocks underlying text bleed-through.
 */
@Composable
fun Modifier.frostedModalSurface(
    shape: Shape = LiquidGlassDefaults.LargeCardShape,
    tintColor: Color = LiquidGlassSemiWhite,
    borderWidth: Dp = 1.3.dp,
    shadowElevation: Dp = 20.dp
): Modifier {
    val isLight = LocalLiquidGlassLightMode.current
    val isGeminiBlue = LocalGeminiBlueMode.current

    val effectiveTint = if (isGeminiBlue && tintColor == LiquidGlassSemiWhite) {
        GeminiAzureAccent
    } else {
        tintColor
    }

    val frostedFillBrush = when {
        isLight && isGeminiBlue -> Brush.verticalGradient(
            colors = listOf(
                Color(0xFFF8FBFF),
                Color(0xFFEDF4FF),
                Color(0xFFE3EEFF)
            )
        )
        isLight -> Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFEFEFF),
                Color(0xFFF3F4F8),
                Color(0xFFE9EBF0)
            )
        )
        isGeminiBlue -> Brush.verticalGradient(
            colors = listOf(
                Color(0xFE0F2145),
                Color(0xFE0B1834),
                Color(0xFF071024)
            )
        )
        else -> Brush.verticalGradient(
            colors = listOf(
                Color(0xFE1A1B23),
                Color(0xFE13141B),
                Color(0xFF0C0D12)
            )
        )
    }

    val borderBrush = when {
        isLight && isGeminiBlue -> Brush.linearGradient(
            colors = listOf(
                Color.White,
                GeminiIceBlue.copy(alpha = 0.88f),
                effectiveTint.copy(alpha = 0.55f),
                Color.White
            )
        )
        isLight -> Brush.linearGradient(
            colors = listOf(
                Color.White,
                Color(0xFFD4D4D8).copy(alpha = 0.80f),
                effectiveTint.copy(alpha = 0.45f),
                Color.White.copy(alpha = 0.92f)
            )
        )
        isGeminiBlue -> Brush.linearGradient(
            colors = listOf(
                GeminiIceBlue.copy(alpha = 0.72f),
                effectiveTint.copy(alpha = 0.48f),
                Color(0xFF38BDF8).copy(alpha = 0.24f),
                effectiveTint.copy(alpha = 0.44f)
            )
        )
        else -> Brush.linearGradient(
            colors = listOf(
                Color(0xFFF8FAFC).copy(alpha = 0.62f),
                effectiveTint.copy(alpha = 0.38f),
                Color.White.copy(alpha = 0.18f),
                effectiveTint.copy(alpha = 0.34f)
            )
        )
    }

    return this
        .then(if (shadowElevation > 0.dp) Modifier.shadow(shadowElevation, shape, clip = false) else Modifier)
        .clip(shape)
        .background(frostedFillBrush)
        .drawBehind {
            val sheenHeight = (size.height * 0.32f).coerceAtMost(76f)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        (if (isGeminiBlue && !isLight) GeminiIceBlue else Color.White)
                            .copy(alpha = if (isLight) 0.50f else 0.08f),
                        effectiveTint.copy(alpha = if (isLight) 0.04f else 0.05f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = sheenHeight
                ),
                cornerRadius = CornerRadius(32f, 32f)
            )
        }
        .border(width = borderWidth, brush = borderBrush, shape = shape)
}

/**
 * Applies hardware window blur-behind & stronger scrim dim on supported Android 12+ (API 31+)
 * windows so underlying chat text is visually softened and never bleeds through modal dialogs.
 */
@Composable
fun ApplyFrostedDialogWindowBlur(
    blurRadiusPx: Int = 42,
    dimAmount: Float = 0.78f
) {
    val view = LocalView.current
    SideEffect {
        runCatching {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@runCatching
            window.setDimAmount(dimAmount.coerceIn(0f, 1f))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply {
                    blurBehindRadius = blurRadiusPx
                }
            }
        }
    }
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = LiquidGlassDefaults.CardShape,
    tintColor: Color = LiquidGlassSemiWhite,
    elevated: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.liquidGlassSurface(
            shape = shape,
            tintColor = tintColor,
            elevated = elevated
        ),
        content = content
    )
}

@Composable
fun LiquidGlassIconBadge(
    icon: ImageVector,
    tint: Color,
    gradientStart: Color,
    gradientEnd: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp,
    contentDescription: String? = null
) {
    val isLight = LocalLiquidGlassLightMode.current
    val isGeminiBlue = LocalGeminiBlueMode.current
    val badgeShape = RoundedCornerShape(11.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(badgeShape)
            .background(
                Brush.linearGradient(
                    colors = when {
                        isGeminiBlue && isLight -> listOf(Color(0x2E1D4ED8), Color(0x182563EB))
                        isGeminiBlue -> listOf(Color(0x552563EB), Color(0x301E3A8A))
                        isLight -> listOf(Color(0x2218181B), Color(0x1218181B))
                        else -> listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.08f))
                    }
                )
            )
            .border(
                width = 0.9.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        (if (isGeminiBlue && !isLight) GeminiIceBlue else Color.White)
                            .copy(alpha = if (isLight) 0.85f else 0.48f),
                        Color.White.copy(alpha = 0.16f)
                    )
                ),
                shape = badgeShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}
