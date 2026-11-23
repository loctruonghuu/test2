package com.liquidsearch.app.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liquidsearch.app.model.GlassThemePreset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Immutable
data class LiquidPalette(
    val glassFillTop: Color,
    val glassFillBottom: Color,
    val borderHighlight: Color,
    val borderMid: Color,
    val borderRefraction: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentSoft: Color,
    val scrim: Color
)

fun paletteForPreset(preset: GlassThemePreset, intensity: Float): LiquidPalette {
    val a = intensity.coerceIn(0.35f, 1.0f)
    return when (preset) {
        GlassThemePreset.WALLPAPER_GLASS -> LiquidPalette(
            glassFillTop = Color.White.copy(alpha = 0.22f * a),
            glassFillBottom = Color(0xFFE0F2FE).copy(alpha = 0.09f * a),
            borderHighlight = Color.White.copy(alpha = 0.58f),
            borderMid = Color.White.copy(alpha = 0.14f),
            borderRefraction = Color(0xFF7DD3FC).copy(alpha = 0.42f),
            textPrimary = Color.White,
            textSecondary = Color.White.copy(alpha = 0.76f),
            accent = Color(0xFF7DD3FC),
            accentSoft = Color(0xFF38BDF8).copy(alpha = 0.24f),
            scrim = Color(0xFF090D16).copy(alpha = 0.32f)
        )
        GlassThemePreset.AURORA_LIQUID -> LiquidPalette(
            glassFillTop = Color.White.copy(alpha = 0.20f * a),
            glassFillBottom = Color(0xFFC4B5FD).copy(alpha = 0.08f * a),
            borderHighlight = Color.White.copy(alpha = 0.56f),
            borderMid = Color(0xFFA5F3FC).copy(alpha = 0.18f),
            borderRefraction = Color(0xFFC084FC).copy(alpha = 0.40f),
            textPrimary = Color.White,
            textSecondary = Color(0xFFE2E8F0).copy(alpha = 0.78f),
            accent = Color(0xFF67E8F9),
            accentSoft = Color(0xFF22D3EE).copy(alpha = 0.22f),
            scrim = Color.Transparent
        )
        GlassThemePreset.OBSIDIAN_FROST -> LiquidPalette(
            glassFillTop = Color(0xFF334155).copy(alpha = 0.42f * a),
            glassFillBottom = Color(0xFF0F172A).copy(alpha = 0.34f * a),
            borderHighlight = Color.White.copy(alpha = 0.34f),
            borderMid = Color.White.copy(alpha = 0.08f),
            borderRefraction = Color(0xFF94A3B8).copy(alpha = 0.28f),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFFCBD5E1).copy(alpha = 0.72f),
            accent = Color(0xFF93C5FD),
            accentSoft = Color(0xFF60A5FA).copy(alpha = 0.20f),
            scrim = Color.Transparent
        )
        GlassThemePreset.CRYSTAL_DAYLIGHT -> LiquidPalette(
            glassFillTop = Color.White.copy(alpha = 0.68f * a),
            glassFillBottom = Color(0xFFE0F2FE).copy(alpha = 0.46f * a),
            borderHighlight = Color.White.copy(alpha = 0.92f),
            borderMid = Color(0xFFBAE6FD).copy(alpha = 0.48f),
            borderRefraction = Color(0xFF38BDF8).copy(alpha = 0.38f),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF334155).copy(alpha = 0.78f),
            accent = Color(0xFF0284C7),
            accentSoft = Color(0xFF0EA5E9).copy(alpha = 0.16f),
            scrim = Color.Transparent
        )
    }
}

/**
 * Animated fluid caustic backdrop rendered for non-wallpaper presets,
 * or a subtle tinted scrim over the live blurred Android wallpaper.
 */
@Composable
fun LiquidGlassBackdrop(
    preset: GlassThemePreset,
    palette: LiquidPalette,
    modifier: Modifier = Modifier
) {
    if (preset.useWallpaperBackdrop) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(palette.scrim)
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "liquid_mesh")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        when (preset) {
            GlassThemePreset.AURORA_LIQUID -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF070B18),
                            Color(0xFF0F172A),
                            Color(0xFF111827)
                        )
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x9938BDF8), Color.Transparent),
                        center = Offset(
                            x = w * (0.25f + 0.15f * cos(phase)),
                            y = h * (0.22f + 0.08f * sin(phase))
                        ),
                        radius = w * 0.85f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x88A855F7), Color.Transparent),
                        center = Offset(
                            x = w * (0.78f + 0.12f * sin(phase)),
                            y = h * (0.58f + 0.10f * cos(phase))
                        ),
                        radius = w * 0.80f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x662DD4BF), Color.Transparent),
                        center = Offset(
                            x = w * (0.35f + 0.14f * cos(phase * 0.8f)),
                            y = h * (0.85f + 0.06f * sin(phase * 1.2f))
                        ),
                        radius = w * 0.72f
                    )
                )
            }

            GlassThemePreset.OBSIDIAN_FROST -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF05070B), Color(0xFF0E131D), Color(0xFF070A10))
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x4460A5FA), Color.Transparent),
                        center = Offset(
                            x = w * (0.72f + 0.08f * cos(phase)),
                            y = h * (0.18f + 0.05f * sin(phase))
                        ),
                        radius = w * 0.75f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x3394A3B8), Color.Transparent),
                        center = Offset(
                            x = w * (0.22f + 0.10f * sin(phase)),
                            y = h * (0.76f + 0.06f * cos(phase))
                        ),
                        radius = w * 0.70f
                    )
                )
            }

            GlassThemePreset.CRYSTAL_DAYLIGHT -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFE0F2FE), Color(0xFFF0F9FF), Color(0xFFEFF6FF))
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x887DD3FC), Color.Transparent),
                        center = Offset(
                            x = w * (0.20f + 0.14f * cos(phase)),
                            y = h * (0.20f + 0.08f * sin(phase))
                        ),
                        radius = w * 0.80f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x77C4B5FD), Color.Transparent),
                        center = Offset(
                            x = w * (0.82f + 0.10f * sin(phase)),
                            y = h * (0.72f + 0.08f * cos(phase))
                        ),
                        radius = w * 0.85f
                    )
                )
            }

            GlassThemePreset.WALLPAPER_GLASS -> Unit
        }
    }
}

/**
 * Core Liquid Glass container featuring:
 * - Translucent vertical glass fill
 * - Diagonal specular rim lighting
 * - Subtle top refractive sheen
 */
@Composable
fun LiquidGlassSurface(
    palette: LiquidPalette,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    borderWidth: Dp = 1.15.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val baseFill = remember(palette) {
        Brush.verticalGradient(
            colors = listOf(palette.glassFillTop, palette.glassFillBottom)
        )
    }
    val rimBrush = remember(palette) {
        Brush.linearGradient(
            colors = listOf(
                palette.borderHighlight,
                palette.borderMid,
                palette.borderRefraction,
                palette.borderHighlight.copy(alpha = 0.65f)
            )
        )
    }

    val clickableModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(brush = baseFill, shape = shape)
            .drawBehind {
                // Soft inner convex top-edge sheen for liquid glass depth
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.42f
                    )
                )
            }
            .border(width = borderWidth, brush = rimBrush, shape = shape)
            .then(clickableModifier),
        content = content
    )
}

@Composable
fun LiquidGlassChip(
    palette: LiquidPalette,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(50)
    val fillBrush = if (selected) {
        Brush.horizontalGradient(
            colors = listOf(
                palette.accent.copy(alpha = 0.36f),
                palette.glassFillTop
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(palette.glassFillTop, palette.glassFillBottom)
        )
    }
    val borderBrush = if (selected) {
        Brush.linearGradient(listOf(palette.borderHighlight, palette.accent))
    } else {
        Brush.linearGradient(listOf(palette.borderHighlight.copy(alpha = 0.55f), palette.borderMid))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(fillBrush, shape)
            .border(1.dp, borderBrush, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        content = content
    )
}
