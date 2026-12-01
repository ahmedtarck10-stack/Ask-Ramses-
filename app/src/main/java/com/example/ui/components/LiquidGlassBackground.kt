package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.ui.theme.GeminiAzureAccent
import com.example.ui.theme.GeminiElectricBlue
import com.example.ui.theme.GeminiIceBlue
import com.example.ui.theme.LiquidGlassFrostTint
import com.example.ui.theme.LiquidGlassSemiWhite
import com.example.ui.theme.LocalGeminiBlueIntensity
import com.example.ui.theme.LocalGeminiBlueMode
import com.example.ui.theme.LocalLiquidGlassLightMode

@Composable
fun LiquidGlassBackground(
    modifier: Modifier = Modifier,
    is3DMode: Boolean = false,
    suppressOpaqueLayer: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val isLight = LocalLiquidGlassLightMode.current
    val isGeminiBlue = LocalGeminiBlueMode.current || !is3DMode
    val blueIntensity = LocalGeminiBlueIntensity.current

    if (suppressOpaqueLayer) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Transparent)
        ) {
            content()
        }
        return
    }

    val infiniteTransition = rememberInfiniteTransition(label = "liquid_glass_ambient")
    val driftProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ambient_drift"
    )

    val baseGradient = when {
        isLight && isGeminiBlue -> Brush.verticalGradient(
            colors = listOf(
                Color(0xFFF4F8FF),
                lerp(Color(0xFFEDF4FF), Color(0xFFDCEBFF), blueIntensity),
                lerp(Color(0xFFE5EFFD), Color(0xFFD0E3FF), blueIntensity),
                Color(0xFFDAE9FF)
            )
        )
        isLight -> Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFAFAFC),
                Color(0xFFF2F2F5),
                Color(0xFFF5F5F7),
                Color(0xFFEBEBEF)
            )
        )
        isGeminiBlue -> Brush.verticalGradient(
            colors = listOf(
                lerp(Color(0xFF030711), Color(0xFF061329), blueIntensity),
                lerp(Color(0xFF060E20), Color(0xFF0A2044), blueIntensity),
                lerp(Color(0xFF091328), Color(0xFF0E2954), blueIntensity),
                lerp(Color(0xFF030814), Color(0xFF051024), blueIntensity)
            )
        )
        else -> Brush.verticalGradient(
            colors = listOf(
                Color(0xFF000000),
                Color(0xFF050507),
                Color(0xFF08080A),
                Color(0xFF000000)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseGradient)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val orbAlphaBoost = if (is3DMode && !isGeminiBlue) 0.58f else 1f

            // Top atmospheric diffusion (Sapphire-Cyan in Gemini Blue mode, neutral pearl in Ramses 3D mode)
            val topOrbCenter = Offset(
                x = w * (0.20f + driftProgress * 0.12f),
                y = h * (0.12f + driftProgress * 0.04f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = when {
                        isLight && isGeminiBlue -> listOf(
                            GeminiIceBlue.copy(alpha = 0.48f * blueIntensity),
                            GeminiAzureAccent.copy(alpha = 0.20f * blueIntensity),
                            Color.Transparent
                        )
                        isLight -> listOf(
                            Color.White.copy(alpha = 0.65f * orbAlphaBoost),
                            Color(0xFFD4D4D8).copy(alpha = 0.22f * orbAlphaBoost),
                            Color.Transparent
                        )
                        isGeminiBlue -> listOf(
                            GeminiElectricBlue.copy(alpha = 0.30f * blueIntensity),
                            GeminiAzureAccent.copy(alpha = 0.14f * blueIntensity),
                            Color.Transparent
                        )
                        else -> listOf(
                            Color.White.copy(alpha = 0.09f * orbAlphaBoost),
                            LiquidGlassSemiWhite.copy(alpha = 0.04f * orbAlphaBoost),
                            Color.Transparent
                        )
                    },
                    center = topOrbCenter,
                    radius = w * 0.78f
                ),
                radius = w * 0.78f,
                center = topOrbCenter
            )

            // Mid-right accent mist
            val midOrbCenter = Offset(
                x = w * (0.86f - driftProgress * 0.12f),
                y = h * (if (is3DMode) 0.56f else 0.38f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = when {
                        isLight && isGeminiBlue -> listOf(
                            Color(0xFFBAE6FD).copy(alpha = 0.42f * blueIntensity),
                            Color(0xFFDBEAFE).copy(alpha = 0.24f),
                            Color.Transparent
                        )
                        isLight -> listOf(
                            Color(0xFFE4E4E7).copy(alpha = 0.32f * orbAlphaBoost),
                            Color.White.copy(alpha = 0.20f * orbAlphaBoost),
                            Color.Transparent
                        )
                        isGeminiBlue -> listOf(
                            Color(0xFF0EA5E9).copy(alpha = 0.24f * blueIntensity),
                            Color(0xFF1D4ED8).copy(alpha = 0.16f * blueIntensity),
                            Color.Transparent
                        )
                        else -> listOf(
                            LiquidGlassFrostTint.copy(alpha = 0.07f * orbAlphaBoost),
                            Color(0xFF27272A).copy(alpha = 0.10f * orbAlphaBoost),
                            Color.Transparent
                        )
                    },
                    center = midOrbCenter,
                    radius = w * 0.68f
                ),
                radius = w * 0.68f,
                center = midOrbCenter
            )

            // Bottom depth ambient refraction
            val bottomOrbCenter = Offset(
                x = w * (0.45f + driftProgress * 0.14f),
                y = h * 0.88f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = when {
                        isLight && isGeminiBlue -> listOf(
                            GeminiAzureAccent.copy(alpha = 0.26f * blueIntensity),
                            Color.White.copy(alpha = 0.18f),
                            Color.Transparent
                        )
                        isLight -> listOf(
                            Color(0xFFD4D4D8).copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.16f),
                            Color.Transparent
                        )
                        isGeminiBlue -> listOf(
                            Color(0xFF1E3A8A).copy(alpha = 0.38f * blueIntensity),
                            GeminiAzureAccent.copy(alpha = 0.12f * blueIntensity),
                            Color.Transparent
                        )
                        else -> listOf(
                            Color(0xFF1F1F23).copy(alpha = 0.42f),
                            Color.White.copy(alpha = 0.04f),
                            Color.Transparent
                        )
                    },
                    center = bottomOrbCenter,
                    radius = w * 0.82f
                ),
                radius = w * 0.82f,
                center = bottomOrbCenter
            )
        }

        content()
    }
}
