package app.lumen.epubreader.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import app.lumen.epubreader.ui.theme.LumenMotion

/**
 * Full-screen atmospheric ocean backdrop seeded with #0B4674.
 * When `useWallpaperBackdrop` is enabled, it leaves the window translucent so the user's
 * live Android system wallpaper shines through beneath a subtle #0B4674 glass wash.
 */
@Composable
fun LumenBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val glass = LocalGlassPalette.current
    val baseColor = if (glass.useWallpaperBackdrop) Color.Transparent else glass.readerBackground
    val orbPrimary = Color(0xFF0B4674).copy(alpha = if (glass.useWallpaperBackdrop) 0.28f else if (glass.isDark) 0.48f else 0.16f)
    val orbSecondary = Color(0xFF1F74B3).copy(alpha = if (glass.useWallpaperBackdrop) 0.18f else if (glass.isDark) 0.26f else 0.11f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(glass.ambientTop, glass.ambientBottom),
                    )
                )
                // Soft ambient radial washes evoking submerged light
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(orbPrimary, Color.Transparent),
                        center = Offset(size.width * 0.18f, size.height * 0.10f),
                        radius = size.width * 0.95f,
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(orbSecondary, Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.82f),
                        radius = size.width * 0.80f,
                    )
                )
            },
        content = content,
    )
}

/**
 * Translucent Material Design 3 glass surface with crisp hairline border and subtle tonal sheen.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(LocalGlassPalette.current.menuCornerRadius),
    strong: Boolean = false,
    useMenuStyle: Boolean = true,
    tonalElevation: Dp = 0.dp,
    borderWidth: Dp = 0.8.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val containerColor = when {
        useMenuStyle && strong -> glass.menuSurfaceStrong
        useMenuStyle -> glass.menuSurface
        strong -> glass.glassSurfaceStrong
        else -> glass.glassSurface
    }
    val contentColor = glass.menuText
    val border = if (glass.menuBorder.alpha > 0.01f && borderWidth > 0.dp) {
        BorderStroke(borderWidth, glass.menuBorder)
    } else null

    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val pressScale by animateFloatAsState(
            targetValue = if (isPressed) 0.972f else 1f,
            animationSpec = LumenMotion.pressSpec(),
            label = "glass_press_scale",
        )
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = modifier.graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            border = border,
            tonalElevation = tonalElevation,
            content = content,
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            border = border,
            tonalElevation = tonalElevation,
            content = content,
        )
    }
}
